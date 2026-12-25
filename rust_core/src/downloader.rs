//! Multi-connection range downloader with pause/resume.
//!
//! Flow: probe (GET `Range: bytes=0-0`) → plan chunks → one worker per connection, each with its own
//! file handle, taking chunks from a shared queue → a monitor that reports progress every 250 ms and saves offsets every second.
//! Invariant: a saved offset never exceeds the bytes already handed to the OS.

use crate::database::{ChunkRow, Db, TaskRow, with_db};
use crate::parser::{
    filename_from_disposition, filename_from_url, is_direct_mime, parse_content_range, sanitize_file_name,
};
use crate::{DownloadObserver, DownloadOutcome, EngineError};
use reqwest::header::{CONTENT_DISPOSITION, CONTENT_RANGE, CONTENT_TYPE, ETAG, HeaderMap, IF_RANGE, LAST_MODIFIED, RANGE, RETRY_AFTER};
use reqwest::{Client, StatusCode};
use std::collections::VecDeque;
use std::mem::DropGuard;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tokio::fs::{File, OpenOptions};
use tokio::io::{AsyncSeekExt, AsyncWriteExt, SeekFrom};
use tokio::task::JoinSet;
use tokio_util::sync::CancellationToken;

/// Progress callbacks cross JNI; whale's UI also refreshes every 250 ms.
const PROGRESS_INTERVAL: Duration = Duration::from_millis(250);
const PERSIST_INTERVAL: Duration = Duration::from_secs(1);
const MAX_CONNECTIONS: u8 = 16;
/// Below this, more connections cost more in handshakes than they gain.
const MIN_CHUNK_BYTES: u64 = 512 * 1024;
/// Large files get more chunks than connections, so one slow connection holds back only its small chunk
/// while the others keep taking new ones.
const CHUNKS_PER_CONNECTION: u64 = 4;
const MIN_QUEUED_CHUNK_BYTES: u64 = 8 * 1024 * 1024;
const MAX_RETRIES: u32 = 3;
/// The longest wait a server can ask for with `Retry-After`, in seconds.
const MAX_RETRY_AFTER: u64 = 60;
/// The reported speed is an average over about this long.
const SPEED_WINDOW: Duration = Duration::from_secs(2);

/// What the server told us about a URL.
#[derive(Debug, Clone)]
pub(crate) struct Probe {
    pub is_direct_file: bool,
    pub total: Option<u64>,
    pub supports_range: bool,
    pub validator: Option<String>,
    pub mime: Option<String>,
    pub file_name: String,
}

/// Everything one download needs. Built by `DownloadEngine::download`.
pub(crate) struct Job {
    pub task_id: String,
    pub url: String,
    pub dest: PathBuf,
    pub connections: u8,
    pub client: Client,
    pub db: Arc<Mutex<Db>>,
    pub observer: Arc<dyn DownloadObserver>,
    /// Cancelled by `pause()`, `discard()` or Kotlin dropping the future.
    pub pause: CancellationToken,
}

/// Shared by the workers and the monitor of one run.
struct Ctx {
    task_id: String,
    url: String,
    part: PathBuf,
    client: Client,
    validator: Option<String>,
    total: Option<u64>,
    /// Child of `Job::pause`; also cancelled when one worker fails, to stop the others.
    stop: CancellationToken,
    /// Start of each chunk; `progress[i] - starts[i]` = bytes done in chunk i.
    starts: Vec<u64>,
    /// Next byte to write per chunk. Updated only after the bytes were written.
    progress: Vec<AtomicU64>,
    /// Seconds the server last asked to wait before the next request.
    retry_after: AtomicU64,
    db: Option<Arc<Mutex<Db>>>,
    observer: Arc<dyn DownloadObserver>,
}

/// The chunks nobody works on yet, as (index, last byte), and the number of workers taking them.
struct Queue {
    pending: VecDeque<(usize, u64)>,
    workers: usize,
}

impl Queue {
    /// The next chunk, or `None` when the calling worker is done.
    fn next(&mut self) -> Option<(usize, u64)> {
        let next = self.pending.pop_front();
        if next.is_none() {
            self.workers -= 1;
        }
        next
    }

    /// Hands `chunk` to the other workers so that the caller can stop. False for the last worker, which must go on.
    fn give_back(&mut self, chunk: (usize, u64)) -> bool {
        if self.workers <= 1 {
            return false;
        }
        self.pending.push_front(chunk);
        self.workers -= 1;
        true
    }
}

impl Ctx {
    fn downloaded(&self) -> u64 {
        self.progress.iter().zip(&self.starts).map(|(p, s)| p.load(Ordering::Acquire) - s).sum()
    }

    fn offsets(&self) -> Vec<u64> {
        self.progress.iter().map(|p| p.load(Ordering::Acquire)).collect()
    }

    async fn persist(&self) -> Result<(), EngineError> {
        let Some(db) = &self.db else { return Ok(()) };
        let (id, offsets) = (self.task_id.clone(), self.offsets());
        with_db(db, move |db| db.save_offsets(&id, &offsets)).await
    }

    fn report(&self, downloaded: u64, speed_bps: u64) {
        // A throwing Kotlin observer must not fail the download.
        let _ = self.observer.on_progress(self.task_id.clone(), downloaded, self.total, speed_bps);
    }
}

pub(crate) async fn probe(client: &Client, url: &str) -> Result<Probe, EngineError> {
    // One byte, not `bytes=0-`: the body is thrown away, so ask for as little as possible.
    let resp = client.get(url).header(RANGE, "bytes=0-0").send().await?;
    let status = resp.status();
    let headers = resp.headers();
    let mime = header(headers, CONTENT_TYPE.as_str());
    let file_name = header(headers, CONTENT_DISPOSITION.as_str())
        .and_then(|v| filename_from_disposition(&v))
        .or_else(|| filename_from_url(resp.url()))
        .map(|n| sanitize_file_name(&n))
        .unwrap_or_else(|| "download".into());
    let (total, supports_range) = if status == StatusCode::PARTIAL_CONTENT {
        match header(headers, CONTENT_RANGE.as_str()).and_then(|v| parse_content_range(&v)) {
            Some(cr) if cr.start == 0 => (cr.total, cr.total.is_some()),
            _ => (None, false),
        }
    } else {
        (resp.content_length(), false)
    };
    let validator = validator_of(headers);
    // Dropping `resp` here closes the connection without reading the body.
    Ok(Probe {
        is_direct_file: status.is_success() && is_direct_mime(mime.as_deref()),
        total,
        supports_range,
        validator,
        mime,
        file_name,
    })
}

pub(crate) async fn run(job: Job) -> Result<DownloadOutcome, EngineError> {
    let part = part_path(&job.dest);
    if let Some(parent) = job.dest.parent() {
        tokio::fs::create_dir_all(parent).await?;
    }

    let (id, url) = (job.task_id.clone(), job.url.clone());
    let saved = with_db(&job.db, move |db| db.load(&id)).await?;
    let (task, chunks) = match saved {
        Some((task, chunks)) if task.url == url && part_matches(&part, task.total).await => (task, chunks),
        _ => {
            let probe = tokio::select! {
                _ = job.pause.cancelled() => return Ok(DownloadOutcome::Paused),
                probe = probe(&job.client, &job.url) => probe?,
            };
            match probe.total {
                Some(total) if probe.supports_range && total > 0 => start_fresh(&job, &part, total, probe.validator).await?,
                _ => return run_single(&job, &part).await,
            }
        }
    };

    let ctx = Arc::new(Ctx {
        task_id: job.task_id.clone(),
        url: job.url.clone(),
        part: part.clone(),
        client: job.client.clone(),
        validator: task.validator,
        total: Some(task.total),
        stop: job.pause.child_token(),
        starts: chunks.iter().map(|c| c.start).collect(),
        progress: chunks.iter().map(|c| AtomicU64::new(c.offset)).collect(),
        retry_after: AtomicU64::new(0),
        db: Some(job.db.clone()),
        observer: job.observer.clone(),
    });

    let monitor = tokio::spawn(monitor(ctx.clone()));
    // Stops the monitor on every exit path, including `?` and panics.
    let _monitor_guard = DropGuard::new(monitor, |handle| handle.abort());

    let pending: VecDeque<(usize, u64)> =
        chunks.iter().enumerate().filter(|(_, c)| c.offset <= c.end).map(|(idx, c)| (idx, c.end)).collect();
    let connections = usize::from(job.connections.clamp(1, MAX_CONNECTIONS)).min(pending.len());
    let queue = Arc::new(Mutex::new(Queue { pending, workers: connections }));
    let mut workers = JoinSet::new();
    for _ in 0..connections {
        workers.spawn(worker(ctx.clone(), queue.clone()));
    }
    let mut first_error = None;
    while let Some(joined) = workers.join_next().await {
        let result = joined.unwrap_or_else(|e| Err(EngineError::Internal { msg: e.to_string() }));
        if let Err(e) = result
            && first_error.is_none()
        {
            first_error = Some(e);
            ctx.stop.cancel();
        }
    }
    // Final save: covers pause, errors and the bytes since the last periodic save.
    ctx.persist().await?;

    if let Some(e) = first_error {
        return Err(e);
    }
    let done = ctx.progress.iter().zip(&chunks).all(|(p, c)| p.load(Ordering::Acquire) > c.end);
    if !done {
        return if job.pause.is_cancelled() {
            Ok(DownloadOutcome::Paused)
        } else {
            Err(EngineError::Internal { msg: "workers stopped before the end".into() })
        };
    }
    ctx.report(ctx.downloaded(), 0);
    finish(&part, &job.dest).await?;
    let id = job.task_id.clone();
    with_db(&job.db, move |db| db.delete(&id)).await?;
    Ok(DownloadOutcome::Completed { path: job.dest.to_string_lossy().into_owned() })
}

/// New range download: allocate the file, then register it. The `.part` file is removed again
/// if registration fails, so no orphan file without resume state is left behind.
async fn start_fresh(
    job: &Job,
    part: &Path,
    total: u64,
    validator: Option<String>,
) -> Result<(TaskRow, Vec<ChunkRow>), EngineError> {
    let file = File::create(part).await?;
    let cleanup = DropGuard::new(part.to_path_buf(), |p| {
        let _ = std::fs::remove_file(p);
    });
    file.set_len(total).await?;
    drop(file);

    let chunks = plan_chunks(total, job.connections);
    let task = TaskRow {
        task_id: job.task_id.clone(),
        url: job.url.clone(),
        dest_path: job.dest.to_string_lossy().into_owned(),
        total,
        validator,
    };
    let (t, c) = (task.clone(), chunks.clone());
    with_db(&job.db, move |db| db.insert_task(&t, &c)).await?;
    let _ = DropGuard::dismiss(cleanup);
    Ok((task, chunks))
}

/// Server without ranges or without a size: one connection, nothing saved, pause means restart.
async fn run_single(job: &Job, part: &Path) -> Result<DownloadOutcome, EngineError> {
    let id = job.task_id.clone();
    with_db(&job.db, move |db| db.delete(&id)).await?;
    let stop = job.pause.child_token();
    let resp = tokio::select! {
        _ = stop.cancelled() => return Ok(DownloadOutcome::Paused),
        resp = job.client.get(&job.url).send() => resp?.error_for_status()?,
    };
    let ctx = Arc::new(Ctx {
        task_id: job.task_id.clone(),
        url: job.url.clone(),
        part: part.to_path_buf(),
        client: job.client.clone(),
        validator: None,
        total: resp.content_length(),
        stop,
        starts: vec![0],
        progress: vec![AtomicU64::new(0)],
        retry_after: AtomicU64::new(0),
        db: None,
        observer: job.observer.clone(),
    });
    let monitor = tokio::spawn(monitor(ctx.clone()));
    let _monitor_guard = DropGuard::new(monitor, |handle| handle.abort());

    let mut file = File::create(part).await?;
    let written = copy_body(&ctx, resp, &mut file, 0, u64::MAX).await?;
    if ctx.stop.is_cancelled() {
        return Ok(DownloadOutcome::Paused);
    }
    if ctx.total.is_some_and(|total| written != total) {
        return Err(EngineError::Network { msg: format!("connection closed after {written} bytes") });
    }
    ctx.report(written, 0);
    drop(file);
    finish(part, &job.dest).await?;
    Ok(DownloadOutcome::Completed { path: job.dest.to_string_lossy().into_owned() })
}

/// Takes chunks from `queue` until it is empty, the run stops, or the server wants fewer connections.
async fn worker(ctx: Arc<Ctx>, queue: Arc<Mutex<Queue>>) -> Result<(), EngineError> {
    let mut file = OpenOptions::new().write(true).open(&ctx.part).await?;
    loop {
        // The guard must be gone before the await below.
        let next = crate::lock(&queue).next();
        match next {
            Some((idx, end)) if !ctx.stop.is_cancelled() => {
                if !download_chunk(&ctx, &mut file, idx, end, &queue).await? {
                    return Ok(());
                }
            }
            _ => return Ok(()),
        }
    }
}

/// Downloads `[progress[idx] ..= end]`, retrying from the current offset on network errors.
/// Returns false when the server throttles and the chunk went back to `queue`: this worker should stop.
async fn download_chunk(ctx: &Ctx, file: &mut File, idx: usize, end: u64, queue: &Mutex<Queue>) -> Result<bool, EngineError> {
    let mut attempt = 0;
    loop {
        let offset = ctx.progress[idx].load(Ordering::Acquire);
        if offset > end || ctx.stop.is_cancelled() {
            return Ok(true);
        }
        match fetch_range(ctx, file, idx, offset, end).await {
            Ok(()) => {}
            Err(e) if e.is_throttled() && crate::lock(queue).give_back((idx, end)) => return Ok(false),
            Err(e) if e.is_retryable() && attempt < MAX_RETRIES => {
                // Retries count per stall, not per chunk: progress since the last failure resets them.
                if ctx.progress[idx].load(Ordering::Acquire) > offset {
                    attempt = 0;
                }
                attempt += 1;
                let asked = if e.is_throttled() { ctx.retry_after.load(Ordering::Acquire) } else { 0 };
                let backoff = Duration::from_secs(asked.max(1 << (attempt - 1)));
                tokio::select! {
                    _ = ctx.stop.cancelled() => return Ok(true),
                    _ = tokio::time::sleep(backoff) => {}
                }
            }
            Err(e) => return Err(e),
        }
    }
}

async fn fetch_range(ctx: &Ctx, file: &mut File, idx: usize, offset: u64, end: u64) -> Result<(), EngineError> {
    let mut req = ctx.client.get(&ctx.url).header(RANGE, format!("bytes={offset}-{end}"));
    if let Some(validator) = &ctx.validator {
        req = req.header(IF_RANGE, validator);
    }
    let resp = tokio::select! {
        _ = ctx.stop.cancelled() => return Ok(()),
        resp = req.send() => resp?,
    };
    match resp.status() {
        StatusCode::PARTIAL_CONTENT => {}
        // A full 200 must never be written at `offset`: that is how files get corrupted.
        // Same validator as before = the server ignores Range; a different one = the file changed.
        StatusCode::OK => {
            let changed = ctx.validator.is_some() && validator_of(resp.headers()) != ctx.validator;
            return Err(if changed { EngineError::ResourceChanged } else { EngineError::RangeNotHonored });
        }
        status => {
            let asked = header(resp.headers(), RETRY_AFTER.as_str()).and_then(|v| v.parse().ok()).unwrap_or(0);
            ctx.retry_after.store(asked.min(MAX_RETRY_AFTER), Ordering::Release);
            return Err(EngineError::Http { status: status.as_u16() });
        }
    }
    let range = header(resp.headers(), CONTENT_RANGE.as_str()).and_then(|v| parse_content_range(&v));
    match range {
        Some(cr) if cr.start == offset && cr.total.is_none_or(|t| Some(t) == ctx.total) => {}
        Some(cr) if cr.start == offset => return Err(EngineError::ResourceChanged),
        _ => return Err(EngineError::RangeNotHonored),
    }
    file.seek(SeekFrom::Start(offset)).await?;
    let new_offset = offset + copy_body(ctx, resp, file, idx, end - offset + 1).await?;
    if new_offset <= end && !ctx.stop.is_cancelled() {
        return Err(EngineError::Network { msg: "connection closed early".into() });
    }
    Ok(())
}

/// Copies at most `limit` bytes from `resp` into `file` and advances `progress[idx]` after each write.
/// Stops early on `ctx.stop`.
async fn copy_body(
    ctx: &Ctx,
    mut resp: reqwest::Response,
    file: &mut File,
    idx: usize,
    limit: u64,
) -> Result<u64, EngineError> {
    let mut written = 0u64;
    while written < limit {
        let chunk = tokio::select! {
            _ = ctx.stop.cancelled() => break,
            chunk = resp.chunk() => chunk?,
        };
        let Some(bytes) = chunk else { break };
        // Never write past the chunk end, even if the server sends more.
        let take = bytes.len().min(usize::try_from(limit - written).unwrap_or(usize::MAX));
        file.write_all(&bytes[..take]).await?;
        // tokio's File finishes the write in the background; flush waits for it, so the
        // offset we publish (and later save) is never ahead of the data.
        file.flush().await?;
        written += take as u64;
        ctx.progress[idx].fetch_add(take as u64, Ordering::AcqRel);
    }
    Ok(written)
}

/// Reports progress and saves offsets until aborted by its `DropGuard`. It never returns,
/// which the never type states in the signature.
async fn monitor(ctx: Arc<Ctx>) -> ! {
    let mut tick = tokio::time::interval(PROGRESS_INTERVAL);
    tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
    let mut last_bytes = ctx.downloaded();
    let mut last_time = Instant::now();
    let mut last_save = Instant::now();
    let mut speed = None;
    loop {
        tick.tick().await;
        let bytes = ctx.downloaded();
        speed = smooth_speed(speed, bytes - last_bytes, last_time.elapsed());
        ctx.report(bytes, speed.unwrap_or(0.0) as u64);
        (last_bytes, last_time) = (bytes, Instant::now());
        if last_save.elapsed() >= PERSIST_INTERVAL {
            // A failed save is retried on the next tick; the final save after the workers reports errors.
            let _ = ctx.persist().await;
            last_save = Instant::now();
        }
    }
}

/// Exponential average of the speed; `None` until the first bytes arrive. Data comes in bursts, so the raw
/// speed of one 250 ms tick jumps around even when the transfer is steady.
fn smooth_speed(previous: Option<f64>, bytes: u64, elapsed: Duration) -> Option<f64> {
    let secs = elapsed.as_secs_f64();
    if secs <= 0.0 || (previous.is_none() && bytes == 0) {
        return previous;
    }
    let now = bytes as f64 / secs;
    let weight = 1.0 - (-secs / SPEED_WINDOW.as_secs_f64()).exp();
    Some(previous.map_or(now, |speed| speed + (now - speed) * weight))
}

fn plan_chunks(total: u64, connections: u8) -> Vec<ChunkRow> {
    let connections = u64::from(connections.clamp(1, MAX_CONNECTIONS));
    // A single connection gains nothing from a queue.
    let queued = if connections > 1 { (connections * CHUNKS_PER_CONNECTION).min(total / MIN_QUEUED_CHUNK_BYTES) } else { 1 };
    let n = connections.min(total / MIN_CHUNK_BYTES).max(queued).max(1);
    let size = total / n;
    (0..n)
        .map(|i| {
            let start = i * size;
            let end = if i == n - 1 { total - 1 } else { start + size - 1 };
            ChunkRow { start, end, offset: start }
        })
        .collect()
}

/// Saved state is only usable if the partial file is still there at full size.
async fn part_matches(part: &Path, total: u64) -> bool {
    tokio::fs::metadata(part).await.is_ok_and(|m| m.len() == total)
}

async fn finish(part: &Path, dest: &Path) -> Result<(), EngineError> {
    OpenOptions::new().write(true).open(part).await?.sync_all().await?;
    tokio::fs::rename(part, dest).await?;
    Ok(())
}

pub(crate) fn part_path(dest: &Path) -> PathBuf {
    let mut name = dest.as_os_str().to_owned();
    name.push(".part");
    PathBuf::from(name)
}

/// If-Range needs a strong validator; a weak ETag would make every resume look like a changed file.
fn validator_of(headers: &HeaderMap) -> Option<String> {
    header(headers, ETAG.as_str())
        .filter(|etag| !etag.starts_with("W/"))
        .or_else(|| header(headers, LAST_MODIFIED.as_str()))
}

fn header(headers: &HeaderMap, name: &str) -> Option<String> {
    headers.get(name)?.to_str().ok().map(str::to_owned)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn chunk_plan_covers_every_byte_once() {
        for (total, conns) in [(1u64, 8u8), (MIN_CHUNK_BYTES * 3 + 7, 8), (10 * 1024 * 1024 + 1, 16), (5_000_000, 0), (4 << 30, 8)] {
            let chunks = plan_chunks(total, conns);
            assert_eq!(chunks[0].start, 0);
            assert_eq!(chunks.last().unwrap().end, total - 1);
            for pair in chunks.windows(2) {
                assert_eq!(pair[0].end + 1, pair[1].start);
            }
            assert!(chunks.len() <= 16 * CHUNKS_PER_CONNECTION as usize);
        }
        assert_eq!(plan_chunks(MIN_CHUNK_BYTES * 3 + 7, 8).len(), 3);
        assert_eq!(plan_chunks(1, 8).len(), 1);
    }

    #[test]
    fn large_files_are_split_into_a_bounded_queue() {
        assert_eq!(plan_chunks(4 << 30, 8).len(), 32);
        assert_eq!(plan_chunks(4 << 30, 255).len(), 64);
        assert_eq!(plan_chunks(4 << 30, 1).len(), 1);
        assert_eq!(plan_chunks(20 << 20, 8).len(), 8, "small files keep one chunk per connection");
    }

    #[test]
    fn reported_speed_is_steady_for_bursty_data_and_follows_real_changes() {
        let tick = Duration::from_millis(250);
        assert_eq!(smooth_speed(None, 0, tick), None);
        // 1 MB/s on average, delivered in every other tick.
        let mut speed = None;
        for i in 0..40 {
            speed = smooth_speed(speed, if i % 2 == 0 { 500_000 } else { 0 }, tick);
            if i > 20 {
                assert!((700_000.0..1_300_000.0).contains(&speed.unwrap()), "{speed:?}");
            }
        }
        // A real stall shows within a few seconds.
        for _ in 0..24 {
            speed = smooth_speed(speed, 0, tick);
        }
        assert!(speed.unwrap() < 100_000.0, "{speed:?}");
    }
}
