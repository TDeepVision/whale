//! Resume state in SQLite (`<state_dir>/state.db`), separate from whale's Room database.
//! Only range-capable downloads with a known size are stored; others restart from zero.

use crate::EngineError;
use rusqlite::{Connection, OptionalExtension, Transaction, params};
use std::path::Path;
use std::sync::{Arc, Mutex, PoisonError};

const SCHEMA_VERSION: i64 = 1;
const SCHEMA: &str = "
CREATE TABLE tasks (
    task_id    TEXT PRIMARY KEY,
    url        TEXT NOT NULL,
    dest_path  TEXT NOT NULL,
    total      INTEGER NOT NULL,
    validator  TEXT
);
CREATE TABLE chunks (
    task_id TEXT NOT NULL REFERENCES tasks(task_id) ON DELETE CASCADE,
    idx     INTEGER NOT NULL,
    start   INTEGER NOT NULL,
    end_    INTEGER NOT NULL,
    offset_ INTEGER NOT NULL,
    PRIMARY KEY (task_id, idx)
);";

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) struct TaskRow {
    pub task_id: String,
    pub url: String,
    /// Final file path; the partial file is this path plus `.part`.
    pub dest_path: String,
    pub total: u64,
    /// Strong ETag or Last-Modified, sent as `If-Range`.
    pub validator: Option<String>,
}

/// One byte range. `end` is inclusive; `offset` is the next byte to write, so the chunk is done when `offset > end`.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) struct ChunkRow {
    pub start: u64,
    pub end: u64,
    pub offset: u64,
}

pub(crate) struct Db {
    conn: Connection,
}

impl Db {
    pub fn open(path: &Path) -> rusqlite::Result<Self> {
        let conn = Connection::open(path)?;
        conn.pragma_update(None, "journal_mode", "WAL")?;
        // With WAL this is still safe against corruption, but no longer waits for the disk at every progress save.
        conn.pragma_update(None, "synchronous", "NORMAL")?;
        conn.pragma_update(None, "foreign_keys", true)?;
        let version: i64 = conn.pragma_query_value(None, "user_version", |r| r.get(0))?;
        if version == 0 {
            conn.execute_batch(SCHEMA)?;
            conn.pragma_update(None, "user_version", SCHEMA_VERSION)?;
        }
        Ok(Self { conn })
    }

    /// Replaces any previous state for this task.
    pub fn insert_task(&mut self, task: &TaskRow, chunks: &[ChunkRow]) -> rusqlite::Result<()> {
        let tx = self.conn.transaction()?;
        tx.execute("DELETE FROM tasks WHERE task_id = ?1", [&task.task_id])?;
        tx.execute(
            "INSERT INTO tasks (task_id, url, dest_path, total, validator) VALUES (?1, ?2, ?3, ?4, ?5)",
            params![task.task_id, task.url, task.dest_path, task.total as i64, task.validator],
        )?;
        insert_chunks(&tx, &task.task_id, chunks)?;
        tx.commit()
    }

    /// Replaces the saved ranges, which can be split while they are downloaded. A task deleted meanwhile (discard)
    /// stays deleted.
    pub fn save_chunks(&mut self, task_id: &str, chunks: &[ChunkRow]) -> rusqlite::Result<()> {
        let tx = self.conn.transaction()?;
        let exists = tx.query_row("SELECT 1 FROM tasks WHERE task_id = ?1", [task_id], |_| Ok(())).optional()?.is_some();
        if !exists {
            return Ok(());
        }
        tx.execute("DELETE FROM chunks WHERE task_id = ?1", [task_id])?;
        insert_chunks(&tx, task_id, chunks)?;
        tx.commit()
    }

    /// The same file now has another link.
    pub fn set_url(&mut self, task_id: &str, url: &str) -> rusqlite::Result<()> {
        self.conn.execute("UPDATE tasks SET url = ?1 WHERE task_id = ?2", [url, task_id])?;
        Ok(())
    }

    pub fn load(&self, task_id: &str) -> rusqlite::Result<Option<(TaskRow, Vec<ChunkRow>)>> {
        let task = self
            .conn
            .query_row(
                "SELECT task_id, url, dest_path, total, validator FROM tasks WHERE task_id = ?1",
                [task_id],
                |r| {
                    Ok(TaskRow {
                        task_id: r.get(0)?,
                        url: r.get(1)?,
                        dest_path: r.get(2)?,
                        total: r.get::<_, i64>(3)? as u64,
                        validator: r.get(4)?,
                    })
                },
            )
            .optional()?;
        let Some(task) = task else { return Ok(None) };
        let chunks = self.chunks(task_id)?;
        Ok(Some((task, chunks)))
    }

    pub fn delete(&mut self, task_id: &str) -> rusqlite::Result<()> {
        self.conn.execute("DELETE FROM tasks WHERE task_id = ?1", [task_id])?;
        Ok(())
    }

    /// Every saved task with its downloaded byte count.
    pub fn list(&self) -> rusqlite::Result<Vec<(TaskRow, u64)>> {
        let mut stmt = self.conn.prepare("SELECT task_id FROM tasks ORDER BY rowid")?;
        let ids: Vec<String> = stmt.query_map([], |r| r.get(0))?.collect::<Result<_, _>>()?;
        let mut out = Vec::with_capacity(ids.len());
        for id in ids {
            if let Some((task, chunks)) = self.load(&id)? {
                out.push((task, downloaded(&chunks)));
            }
        }
        Ok(out)
    }

    fn chunks(&self, task_id: &str) -> rusqlite::Result<Vec<ChunkRow>> {
        let mut stmt = self
            .conn
            .prepare("SELECT start, end_, offset_ FROM chunks WHERE task_id = ?1 ORDER BY idx")?;
        stmt.query_map([task_id], |r| {
            Ok(ChunkRow {
                start: r.get::<_, i64>(0)? as u64,
                end: r.get::<_, i64>(1)? as u64,
                offset: r.get::<_, i64>(2)? as u64,
            })
        })?
        .collect()
    }
}

fn insert_chunks(tx: &Transaction, task_id: &str, chunks: &[ChunkRow]) -> rusqlite::Result<()> {
    let mut insert = tx.prepare_cached("INSERT INTO chunks (task_id, idx, start, end_, offset_) VALUES (?1, ?2, ?3, ?4, ?5)")?;
    for (idx, c) in chunks.iter().enumerate() {
        insert.execute(params![task_id, idx as i64, c.start as i64, c.end as i64, c.offset as i64])?;
    }
    Ok(())
}

pub(crate) fn downloaded(chunks: &[ChunkRow]) -> u64 {
    chunks.iter().map(|c| c.offset - c.start).sum()
}

/// Runs a database call on the blocking pool so tokio workers never wait on disk.
pub(crate) async fn with_db<T: Send + 'static>(
    db: &Arc<Mutex<Db>>,
    f: impl FnOnce(&mut Db) -> rusqlite::Result<T> + Send + 'static,
) -> Result<T, EngineError> {
    let db = db.clone();
    tokio::task::spawn_blocking(move || f(&mut db.lock().unwrap_or_else(PoisonError::into_inner)))
        .await
        .map_err(|e| EngineError::Internal { msg: e.to_string() })?
        .map_err(EngineError::from)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn round_trip_and_delete() {
        let dir = crate::tests::temp_dir("db");
        let mut db = Db::open(&dir.join("state.db")).unwrap();
        let task = TaskRow {
            task_id: "t1".into(),
            url: "https://x/y".into(),
            dest_path: "/d/y".into(),
            total: 100,
            validator: Some("\"abc\"".into()),
        };
        let chunks = [ChunkRow { start: 0, end: 49, offset: 0 }, ChunkRow { start: 50, end: 99, offset: 50 }];
        db.insert_task(&task, &chunks).unwrap();
        // The second range was split meanwhile.
        let split = [ChunkRow { start: 0, end: 49, offset: 10 }, ChunkRow { start: 50, end: 79, offset: 60 }, ChunkRow { start: 80, end: 99, offset: 80 }];
        db.save_chunks("t1", &split).unwrap();
        db.set_url("t1", "https://x/new").unwrap();
        let (loaded, saved) = db.load("t1").unwrap().unwrap();
        assert_eq!(loaded, TaskRow { url: "https://x/new".into(), ..task });
        assert_eq!(saved, split);
        assert_eq!(downloaded(&saved), 20);
        assert_eq!(db.list().unwrap().len(), 1);
        db.delete("t1").unwrap();
        assert!(db.load("t1").unwrap().is_none());
        // Progress for a deleted task is a no-op, not a resurrection.
        db.save_chunks("t1", &split).unwrap();
        assert!(db.list().unwrap().is_empty());
        drop(db);
        // Reopening keeps the schema.
        assert!(Db::open(&dir.join("state.db")).unwrap().list().unwrap().is_empty());
    }
}
