//! whale's direct-download engine, exposed to Kotlin through UniFFI (proc-macros, no .udl).
//!
//! Kotlin keeps the UI, task list, foreground service, MediaStore export and history.
//! Rust owns HTTP, chunking, file writes and resume state for direct-file links.
//!
//! Threading rules:
//! - Exported functions never block on the network: work runs on the engine's own tokio runtime.
//! - No lock is held while calling into Kotlin, so a re-entrant `pause()` cannot deadlock.

uniffi::setup_scaffolding!();

mod database;
mod downloader;
mod parser;

use database::{Db, with_db};
use std::collections::HashMap;
use std::mem::DropGuard;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::time::Duration;
use tokio::runtime::Runtime;
use tokio_util::sync::CancellationToken;

/// Implemented in Kotlin. Called at most every 250 ms per task from an engine thread.
/// Keep it cheap: update a StateFlow and return.
#[uniffi::export(foreign)]
pub trait DownloadObserver: Send + Sync {
    fn on_progress(
        &self,
        task_id: String,
        downloaded: u64,
        total: Option<u64>,
        speed_bps: u64,
    ) -> Result<(), ObserverError>;
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ProbeResult {
    /// False for web pages and HLS/DASH manifests: send those to yt-dlp.
    pub is_direct_file: bool,
    pub total_bytes: Option<u64>,
    pub supports_range: bool,
    /// Already sanitised; safe to use as a file name.
    pub file_name: String,
    pub mime_type: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum DownloadOutcome {
    Completed { path: String },
    /// Partial file and offsets are kept; call `download` again with the same task id to resume.
    Paused,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ResumableTask {
    pub task_id: String,
    pub url: String,
    pub dest_path: String,
    pub downloaded: u64,
    pub total: u64,
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum EngineError {
    #[error("network error: {msg}")]
    Network { msg: String },
    #[error("HTTP status {status}")]
    Http { status: u16 },
    #[error("the server ignored the byte range")]
    RangeNotHonored,
    /// The file on the server changed since the download started. Discard and start over.
    #[error("the file changed on the server")]
    ResourceChanged,
    #[error("this task is already running")]
    AlreadyRunning,
    #[error("I/O error: {msg}")]
    Io { msg: String },
    #[error("database error: {msg}")]
    Database { msg: String },
    #[error("internal error: {msg}")]
    Internal { msg: String },
}

impl EngineError {
    fn is_retryable(&self) -> bool {
        match self {
            Self::Network { .. } => true,
            Self::Http { status } => *status == 408 || *status == 429 || *status >= 500,
            _ => false,
        }
    }

    /// The server refuses more connections for now; nginx answers 503 for that by default.
    fn is_throttled(&self) -> bool {
        matches!(self, Self::Http { status: 429 | 503 })
    }
}

impl From<reqwest::Error> for EngineError {
    fn from(e: reqwest::Error) -> Self {
        match e.status() {
            Some(status) => Self::Http { status: status.as_u16() },
            None => Self::Network { msg: e.to_string() },
        }
    }
}

impl From<std::io::Error> for EngineError {
    fn from(e: std::io::Error) -> Self {
        Self::Io { msg: e.to_string() }
    }
}

impl From<rusqlite::Error> for EngineError {
    fn from(e: rusqlite::Error) -> Self {
        Self::Database { msg: e.to_string() }
    }
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum ObserverError {
    #[error("observer failed: {msg}")]
    Unexpected { msg: String },
}

/// Without this, an exception thrown by the Kotlin observer would panic in Rust.
impl From<uniffi::UnexpectedUniFFICallbackError> for ObserverError {
    fn from(e: uniffi::UnexpectedUniFFICallbackError) -> Self {
        Self::Unexpected { msg: e.reason }
    }
}

/// Create once (Hilt `@Singleton`) and keep for the app's lifetime.
#[derive(uniffi::Object)]
pub struct DownloadEngine {
    /// `Option` only so `Drop` can shut it down without blocking (see below).
    runtime: Option<Runtime>,
    client: reqwest::Client,
    db: Arc<Mutex<Db>>,
    /// Pause token per running task.
    active: Arc<Mutex<HashMap<String, CancellationToken>>>,
}

#[uniffi::export]
impl DownloadEngine {
    /// `state_dir` holds `state.db`; use a folder `cleanupAll()` never touches, e.g. `filesDir/rust_core`.
    #[uniffi::constructor]
    pub fn new(state_dir: String, user_agent: String) -> Result<Arc<Self>, EngineError> {
        std::fs::create_dir_all(&state_dir)?;
        let db = Db::open(&Path::new(&state_dir).join("state.db"))?;
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(4)
            .thread_name("whale-dl")
            .enable_all()
            .build()?;
        // No total `timeout()`: it would cut every download that takes longer than the limit.
        let client = reqwest::Client::builder()
            .user_agent(user_agent)
            .connect_timeout(Duration::from_secs(15))
            .read_timeout(Duration::from_secs(30))
            .build()?;
        Ok(Arc::new(Self {
            runtime: Some(runtime),
            client,
            db: Arc::new(Mutex::new(db)),
            active: Arc::new(Mutex::new(HashMap::new())),
        }))
    }

    /// Asks the server about `url` (one GET whose body is not read).
    pub async fn probe(&self, url: String) -> Result<ProbeResult, EngineError> {
        let client = self.client.clone();
        let probe = self.spawn(async move { downloader::probe(&client, &url).await }).await?;
        Ok(ProbeResult {
            is_direct_file: probe.is_direct_file,
            total_bytes: probe.total,
            supports_range: probe.supports_range,
            file_name: probe.file_name,
            mime_type: probe.mime,
        })
    }

    /// Downloads `url` to `dest_dir/file_name`, resuming saved progress for `task_id` when the URL matches.
    /// Returns once completed or paused. Cancelling the Kotlin coroutine pauses the download.
    pub async fn download(
        &self,
        task_id: String,
        url: String,
        dest_dir: String,
        file_name: String,
        connections: u8,
        observer: Arc<dyn DownloadObserver>,
    ) -> Result<DownloadOutcome, EngineError> {
        let pause = CancellationToken::new();
        {
            let mut active = lock(&self.active);
            if active.contains_key(&task_id) {
                return Err(EngineError::AlreadyRunning);
            }
            active.insert(task_id.clone(), pause.clone());
        }
        // UniFFI drops this future when the Kotlin coroutine is cancelled. The spawned download
        // keeps running, so stop it gracefully (offsets saved) instead of leaving it orphaned.
        let _pause_on_drop = DropGuard::new(pause.clone(), |token| token.cancel());

        let job = downloader::Job {
            task_id: task_id.clone(),
            url,
            dest: PathBuf::from(dest_dir).join(parser::sanitize_file_name(&file_name)),
            connections,
            client: self.client.clone(),
            db: self.db.clone(),
            observer,
            pause,
        };
        let active = self.active.clone();
        self.spawn(async move {
            // Unregister when the download really ends (even if it panics), not when Kotlin stops waiting.
            let _unregister = DropGuard::new((active, task_id), |(active, id)| {
                lock(&active).remove(&id);
            });
            downloader::run(job).await
        })
        .await
    }

    /// Requests a pause; `download` then returns `Paused`. No-op for unknown or finished tasks.
    pub fn pause(&self, task_id: String) {
        if let Some(token) = lock(&self.active).get(&task_id) {
            token.cancel();
        }
    }

    /// Stops the task if running and forgets its saved progress. Kotlin deletes the files.
    pub async fn discard(&self, task_id: String) -> Result<(), EngineError> {
        self.pause(task_id.clone());
        let (active, db) = (self.active.clone(), self.db.clone());
        self.spawn(async move {
            // shortcut: polls until the task unregisters (pause stops it within a few ms); use a Notify if this ever matters.
            while lock(&active).contains_key(&task_id) {
                tokio::time::sleep(Duration::from_millis(20)).await;
            }
            with_db(&db, move |db| db.delete(&task_id)).await
        })
        .await
    }

    /// Unfinished range downloads, to rebuild whale's task list after an app restart.
    pub fn list_resumable(&self) -> Result<Vec<ResumableTask>, EngineError> {
        let rows = lock(&self.db).list()?;
        Ok(rows
            .into_iter()
            .map(|(task, downloaded)| ResumableTask {
                task_id: task.task_id,
                url: task.url,
                dest_path: task.dest_path,
                downloaded,
                total: task.total,
            })
            .collect())
    }
}

impl DownloadEngine {
    /// Runs `fut` on the engine runtime and awaits it from any executor (Kotlin's included).
    async fn spawn<T: Send + 'static>(
        &self,
        fut: impl Future<Output = Result<T, EngineError>> + Send + 'static,
    ) -> Result<T, EngineError> {
        let runtime = self.runtime.as_ref().expect("runtime lives until drop");
        runtime
            .spawn(fut)
            .await
            .map_err(|e| EngineError::Internal { msg: e.to_string() })?
    }
}

impl Drop for DownloadEngine {
    /// A plain `Runtime` drop panics when it happens on an async thread; this never blocks.
    fn drop(&mut self) {
        if let Some(runtime) = self.runtime.take() {
            runtime.shutdown_background();
        }
    }
}

/// A panic elsewhere must not make every later call fail, so poisoning is ignored.
fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

#[cfg(test)]
mod tests;
