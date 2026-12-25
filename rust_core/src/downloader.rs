//! Multi-connection range downloader with pause/resume.
//!
//! Flow: probe (GET `Range: bytes=0-0`) → plan ranges → a few workers, each with its own connection and file handle,
//! taking bytes from [`Ranges`] → more workers while that makes it faster → a monitor that reports progress every
//! 250 ms and saves it every second.
//! Invariant: a saved offset never exceeds the bytes already handed to the OS.

use crate::database::{ChunkRow, Db, TaskRow, with_db};
use crate::parser::{
    filename_from_disposition, filename_from_url, is_direct_mime, parse_content_range, sanitize_file_name,
};
use crate::ranges::{Next, Ramp, Ranges, connections_for, plan};
use crate::{DownloadObserver, DownloadOutcome, EngineError, lock};
use reqwest::header::{CONTENT_DISPOSITION, CONTENT_RANGE, CONTENT_TYPE, ETAG, HeaderMap, IF_RANGE, LAST_MODIFIED, RANGE, RETRY_AFTER};
use reqwest::{Client, StatusCode};
use std::fs::{File, OpenOptions};
use std::io::{Seek, SeekFrom, Write};
use std::mem::DropGuard;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tokio::task::JoinSet;
use tokio_util::sync::CancellationToken;

/// Progress callbacks cross JNI; whale's UI also refreshes every 250 ms.
const PROGRESS_INTERVAL: Duration = Duration::from_millis(250);
const PERSIST_INTERVAL: Duration = Duration::from_secs(1);
const RAMP_INTERVAL: Duration = Duration::from_millis(500);
/// How soon a worker without work looks again.
const IDLE_INTERVAL: Duration = Duration::from_millis(200);
const MAX_CONNECTIONS: u8 = 16;
/// Data is collected up to this size, or for `WRITE_INTERVAL`, and then written at once: the network delivers about
/// 16 KiB at a time, and a trip to the disk thread for each of them costs a weak phone more than the write itself.
/// It is also all the memory a connection needs.
const WRITE_BYTES: usize = 256 * 1024;
const WRITE_INTERVAL: Duration = Duration::from_millis(200);
/// Failed attempts in a row for one range when the server answers with an error.
const MAX_RETRIES: u32 = 3;
/// Without any data for this long the download fails. It has to outlast a change of network.
const MAX_OUTAGE: Duration = Duration::from_secs(if cfg!(test) { 20 } else { 60 });
const MAX_BACKOFF_SECS: u64 = 8;
/// A connection that goes quiet in the middle of a body is replaced: after a change of network it never recovers.
const READ_STALL: Duration = Duration::from_secs(10);
/// The longest wait a server can ask for with `Retry-After`, in seconds.
const MAX_RETRY_AFTER: u64 = 60;
/// The reported speed is an average over about this long.
const SPEED_WINDOW: Duration = Duration::from_secs(2);

/// What the server told us about a URL.
#[derive(Debug, Clone)]
pub(crate) struct Probe {
    pub status: StatusCode,
    pub is_direct_file: bool,
    pub total: Option<u64>,
    pub supports_range: bool,
    pub validator: Option<String>,
    pub mime: Option<String>,
    pub file_name: String,
}

/// How to ask the server, beyond the URL.
#[derive(Debug, Clone, Default)]
pub(crate) struct RequestOptions {
    pub headers: HeaderMap,
    /// Some servers slow down or refuse requests for more than this many bytes.
    pub max_bytes: Option<u64>,
}

/// Everything one download needs. Built by `DownloadEngine::download`.
pub(crate) struct Job {
    pub task_id: String,
    pub url: String,
    pub options: RequestOptions,
    pub dest: PathBuf,
    pub connections: u8,
    pub client: Client,
    pub db: Arc<Mutex<Db>>,
    pub observer: Arc<dyn DownloadObserver>,
    /// Cancelled by `pause()`, `discard()` or Kotlin dropping the future.
    pub pause: CancellationToken,
}

impl Job {
    fn connections_for(&self, total: u64) -> usize {
        connections_for(total, usize::from(self.connections.clamp(1, MAX_CONNECTIONS)))
    }
}

/// Shared by the workers and the monitor of one run.
struct Ctx {
    task_id: String,
    url: String,
    options: RequestOptions,
    part: PathBuf,
    client: Client,
    validator: Option<String>,
    total: Option<u64>,
    /// Child of `Job::pause`; also cancelled when one worker fails, to stop the others.
    stop: CancellationToken,
    /// Cancelled when everything is written, so that waiting workers end at once.
    complete: CancellationToken,
    ranges: Mutex<Ranges>,
    /// The average speed that is also shown, in bytes per second.
    speed: AtomicU64,
    /// Seconds the server last asked to wait before the next request.
    retry_after: AtomicU64,
    /// Set when the server turned a connection away.
    refused: AtomicBool,
    db: Option<Arc<Mutex<Db>>>,
    observer: Arc<dyn DownloadObserver>,
}

impl Ctx {
    fn new(job: &Job, part: &Path, rows: &[ChunkRow], total: Option<u64>, validator: Option<String>, db: Option<Arc<Mutex<Db>>>) -> Arc<Self> {
        Arc::new(Self {
            task_id: job.task_id.clone(),
            url: job.url.clone(),
            options: job.options.clone(),
            part: part.to_path_buf(),
            client: job.client.clone(),
            validator,
            total,
            stop: job.pause.child_token(),
            complete: CancellationToken::new(),
            ranges: Mutex::new(Ranges::new(rows)),
            speed: AtomicU64::new(0),
            retry_after: AtomicU64::new(0),
            refused: AtomicBool::new(false),
            db,
            observer: job.observer.clone(),
        })
    }

    async fn persist(&self) -> Result<(), EngineError> {
        let Some(db) = &self.db else { return Ok(()) };
        let (id, rows) = (self.task_id.clone(), lock(&self.ranges).rows());
        with_db(db, move |db| db.save_chunks(&id, &rows)).await
    }

    fn report(&self, downloaded: u64, speed_bps: u64) {
        // A throwing Kotlin observer must not fail the download.
        let _ = self.observer.on_progress(self.task_id.clone(), downloaded, self.total, speed_bps);
    }

    /// Splitting a range costs a new connection, so both halves should keep it busy for about half a second.
    fn min_split(&self) -> u64 {
        self.speed.load(Ordering::Relaxed) / lock(&self.ranges).workers.max(1) as u64 / 2
    }
}

pub(crate) async fn probe(client: &Client, url: &str, headers: &HeaderMap) -> Result<Probe, EngineError> {
    // One byte, not `bytes=0-`: the body is thrown away, so ask for as little as possible.
    let resp = client.get(url).headers(headers.clone()).header(RANGE, "bytes=0-0").send().await?;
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
        status,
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

    let id = job.task_id.clone();
    let saved = match with_db(&job.db, move |db| db.load(&id)).await? {
        Some((task, chunks)) if part_matches(&part, task.total).await => Some((task, chunks)),
        _ => None,
    };
    let (task, chunks) = match saved {
        Some((task, chunks)) if task.url == job.url => (task, chunks),
        saved => {
            let probe = tokio::select! {
                _ = job.pause.cancelled() => return Ok(DownloadOutcome::Paused),
                probe = probe(&job.client, &job.url, &job.options.headers) => probe?,
            };
            if !probe.status.is_success() {
                // The saved progress stays: the next link may work.
                return Err(EngineError::Http { status: probe.status.as_u16() });
            }
            match (probe.total, saved) {
                // Links of media sites expire. A new link to the very same file carries on where the old one stopped.
                (Some(total), Some((task, chunks)))
                    if probe.supports_range && total == task.total && probe.validator.is_some() && probe.validator == task.validator =>
                {
                    let (id, url) = (job.task_id.clone(), job.url.clone());
                    with_db(&job.db, move |db| db.set_url(&id, &url)).await?;
                    (task, chunks)
                }
                (Some(total), _) if probe.supports_range && total > 0 => start_fresh(&job, &part, total, probe.validator).await?,
                _ => return run_single(&job, &part).await,
            }
        }
    };

    let ctx = Ctx::new(&job, &part, &chunks, Some(task.total), task.validator, Some(job.db.clone()));
    let monitor = tokio::spawn(monitor(ctx.clone()));
    // Stops the monitor on every exit path, including `?` and panics.
    let _monitor_guard = DropGuard::new(monitor, |handle| handle.abort());

    let result = run_workers(&ctx, job.connections_for(task.total)).await;
    // Final save: covers pause, errors and the bytes since the last periodic save.
    ctx.persist().await?;
    result?;
    if !lock(&ctx.ranges).is_complete() {
        return if job.pause.is_cancelled() {
            Ok(DownloadOutcome::Paused)
        } else {
            Err(EngineError::Internal { msg: "workers stopped before the end".into() })
        };
    }
    ctx.report(task.total, 0);
    finish(&part, &job.dest).await?;
    let id = job.task_id.clone();
    with_db(&job.db, move |db| db.delete(&id)).await?;
    Ok(DownloadOutcome::Completed { path: job.dest.to_string_lossy().into_owned() })
}

/// Runs workers until everything is downloaded, one of them fails, or the download is paused.
async fn run_workers(ctx: &Arc<Ctx>, limit: usize) -> Result<(), EngineError> {
    let mut workers = JoinSet::new();
    let mut started = 0;
    let mut start = |workers: &mut JoinSet<_>, count: usize| {
        let count = {
            let mut ranges = lock(&ctx.ranges);
            let count = if ranges.is_complete() { 0 } else { count };
            ranges.workers += count;
            count
        };
        for _ in 0..count {
            started += 1;
            workers.spawn(worker(ctx.clone(), started));
        }
    };
    start(&mut workers, limit.min(Ramp::START));

    let mut ramp = Ramp::new(limit);
    let mut tick = tokio::time::interval(RAMP_INTERVAL);
    tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Delay);
    let mut last = (lock(&ctx.ranges).downloaded(), Instant::now());
    let mut first_error = None;
    loop {
        tokio::select! {
            joined = workers.join_next() => {
                let Some(joined) = joined else { break };
                let result = joined.unwrap_or_else(|e| Err(EngineError::Internal { msg: e.to_string() }));
                if let Err(e) = result && first_error.is_none() {
                    first_error = Some(e);
                    ctx.stop.cancel();
                }
            }
            _ = tick.tick(), if !ctx.stop.is_cancelled() => {
                let now = Instant::now();
                let min_split = ctx.min_split();
                let (bytes, running, has_work, quiet) = {
                    let ranges = lock(&ctx.ranges);
                    (ranges.downloaded(), ranges.workers, ranges.has_work(min_split), ranges.quiet_for())
                };
                // Requests that hang report no error themselves.
                if quiet >= MAX_OUTAGE && first_error.is_none() {
                    first_error = Some(EngineError::Network { msg: "no data received".into() });
                    ctx.stop.cancel();
                    continue;
                }
                let secs = now.duration_since(last.1).as_secs_f64();
                // The first tick comes at once and measures nothing.
                if secs < RAMP_INTERVAL.as_secs_f64() / 2.0 {
                    continue;
                }
                let speed = (bytes - last.0) as f64 / secs;
                last = (bytes, now);
                let more = ramp.step(running, speed, ctx.refused.swap(false, Ordering::Relaxed), now);
                if has_work {
                    start(&mut workers, more);
                }
            }
        }
    }
    first_error.map_or(Ok(()), Err)
}

/// New range download: allocate the file, then register it. The `.part` file is removed again
/// if registration fails, so no orphan file without resume state is left behind.
async fn start_fresh(
    job: &Job,
    part: &Path,
    total: u64,
    validator: Option<String>,
) -> Result<(TaskRow, Vec<ChunkRow>), EngineError> {
    let file = tokio::fs::File::create(part).await?;
    let cleanup = DropGuard::new(part.to_path_buf(), |p| {
        let _ = std::fs::remove_file(p);
    });
    file.set_len(total).await?;
    drop(file);

    let chunks = plan(total, job.connections_for(total));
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
    let resp = tokio::select! {
        _ = job.pause.cancelled() => return Ok(DownloadOutcome::Paused),
        resp = job.client.get(&job.url).headers(job.options.headers.clone()).send() => resp?.error_for_status()?,
    };
    let total = resp.content_length();
    let everything = ChunkRow { start: 0, end: u64::MAX - 1, offset: 0 };
    let ctx = Ctx::new(job, part, &[everything], total, None, None);
    let monitor = tokio::spawn(monitor(ctx.clone()));
    let _monitor_guard = DropGuard::new(monitor, |handle| handle.abort());

    tokio::fs::File::create(part).await?;
    let Next::Range(idx, lost) = lock(&ctx.ranges).next(0, 0) else { unreachable!("one free range") };
    let mut out = Output::open(part)?;
    copy_body(&ctx, resp, &mut out, idx, 0, &lost).await?;
    if ctx.stop.is_cancelled() {
        return Ok(DownloadOutcome::Paused);
    }
    let written = lock(&ctx.ranges).downloaded();
    if ctx.total.is_some_and(|total| written != total) {
        return Err(EngineError::Network { msg: format!("connection closed after {written} bytes") });
    }
    ctx.report(written, 0);
    drop(out);
    finish(part, &job.dest).await?;
    Ok(DownloadOutcome::Completed { path: job.dest.to_string_lossy().into_owned() })
}

/// Downloads ranges until none is left, the run stops, or the server wants fewer connections.
async fn worker(ctx: Arc<Ctx>, id: usize) -> Result<(), EngineError> {
    let mut out = Output::open(&ctx.part)?;
    while !ctx.stop.is_cancelled() {
        let min_split = ctx.min_split();
        // The guard must be gone before the awaits below.
        let next = lock(&ctx.ranges).next(id, min_split);
        match next {
            Next::Range(idx, lost) => {
                if !download_range(&ctx, &mut out, idx, id, &lost).await? {
                    return Ok(());
                }
            }
            Next::Wait => tokio::select! {
                _ = ctx.stop.cancelled() => {}
                _ = ctx.complete.cancelled() => {}
                _ = tokio::time::sleep(IDLE_INTERVAL) => {}
            },
            Next::Done => {
                ctx.complete.cancel();
                break;
            }
        }
    }
    Ok(())
}

/// Downloads what is left of a range, retrying from the current offset.
/// Returns false when the server throttles and the range was given back: this worker should stop.
async fn download_range(ctx: &Ctx, out: &mut Output, idx: usize, worker: usize, lost: &CancellationToken) -> Result<bool, EngineError> {
    loop {
        let rest = lock(&ctx.ranges).rest(idx, worker);
        let Some((offset, end)) = rest.filter(|_| !ctx.stop.is_cancelled()) else { return Ok(true) };
        let end = ctx.options.max_bytes.map_or(end, |max| end.min(offset + max.max(1) - 1));
        let Err(error) = fetch_range(ctx, out, idx, worker, (offset, end), lost).await else { continue };
        if !error.is_retryable() {
            return Err(error);
        }
        if error.is_throttled() {
            ctx.refused.store(true, Ordering::Relaxed);
        }
        let backoff = {
            let mut ranges = lock(&ctx.ranges);
            if error.is_throttled() && ranges.give_back(idx, worker) {
                return Ok(false);
            }
            let failures = ranges.failed(idx);
            let give_up = match error {
                EngineError::Network { .. } => ranges.quiet_for() >= MAX_OUTAGE,
                _ => failures > MAX_RETRIES,
            };
            if give_up {
                return Err(error);
            }
            let asked = if error.is_throttled() { ctx.retry_after.load(Ordering::Acquire) } else { 0 };
            let backoff = Duration::from_secs(asked.max((1 << (failures - 1).min(10)).min(MAX_BACKOFF_SECS)));
            ranges.waits(idx, backoff, error.is_throttled());
            backoff
        };
        tokio::select! {
            _ = ctx.stop.cancelled() => return Ok(true),
            _ = lost.cancelled() => return Ok(true),
            _ = tokio::time::sleep(backoff) => {}
        }
    }
}

async fn fetch_range(
    ctx: &Ctx,
    out: &mut Output,
    idx: usize,
    worker: usize,
    (offset, end): (u64, u64),
    lost: &CancellationToken,
) -> Result<(), EngineError> {
    let mut req = ctx.client.get(&ctx.url).headers(ctx.options.headers.clone()).header(RANGE, format!("bytes={offset}-{end}"));
    if let Some(validator) = &ctx.validator {
        req = req.header(IF_RANGE, validator);
    }
    let resp = tokio::select! {
        _ = ctx.stop.cancelled() => return Ok(()),
        _ = lost.cancelled() => return Ok(()),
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
        // The file is now shorter than the offset.
        StatusCode::RANGE_NOT_SATISFIABLE => return Err(EngineError::ResourceChanged),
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
    copy_body(ctx, resp, out, idx, worker, lost).await?;
    // Another worker may have taken over a part or all of the range meanwhile.
    let rest = lock(&ctx.ranges).rest(idx, worker);
    match rest {
        Some((offset, _)) if offset <= end && !ctx.stop.is_cancelled() => Err(EngineError::Network { msg: "connection closed early".into() }),
        _ => Ok(()),
    }
}

/// The partial file and the data collected for its next write.
struct Output {
    file: Arc<File>,
    buffer: Vec<u8>,
}

impl Output {
    fn open(path: &Path) -> Result<Self, EngineError> {
        Ok(Self { file: Arc::new(OpenOptions::new().write(true).open(path)?), buffer: Vec::new() })
    }

    /// Writes the collected data as far as the range still belongs to `worker`. False when none of the rest does.
    async fn write(&mut self, ctx: &Ctx, idx: usize, worker: usize) -> Result<bool, EngineError> {
        if self.buffer.is_empty() {
            return Ok(true);
        }
        let claimed = lock(&ctx.ranges).claim(idx, worker, self.buffer.len());
        let Some((offset, len)) = claimed else {
            self.buffer.clear();
            return Ok(false);
        };
        let (file, mut buffer) = (self.file.clone(), std::mem::take(&mut self.buffer));
        let all = len == buffer.len();
        let written = tokio::task::spawn_blocking(move || {
            let mut file = &*file;
            file.seek(SeekFrom::Start(offset))?;
            file.write_all(&buffer[..len])?;
            buffer.clear();
            Ok::<_, std::io::Error>(buffer)
        })
        .await
        .map_err(|e| EngineError::Internal { msg: e.to_string() })
        .and_then(|result| result.map_err(EngineError::from));
        match written {
            Ok(buffer) => {
                self.buffer = buffer;
                lock(&ctx.ranges).written(idx);
                Ok(all)
            }
            Err(e) => {
                lock(&ctx.ranges).unclaim(idx);
                Err(e)
            }
        }
    }
}

/// Copies the body into the range until it ends, the range is finished or taken over, or the run stops.
/// Whatever arrived before an error is kept.
async fn copy_body(
    ctx: &Ctx,
    mut resp: reqwest::Response,
    out: &mut Output,
    idx: usize,
    worker: usize,
    lost: &CancellationToken,
) -> Result<(), EngineError> {
    // A download that cannot resume has more to lose from giving up on a slow server.
    let patience = if ctx.db.is_some() { READ_STALL } else { MAX_OUTAGE };
    let mut last_write = Instant::now();
    let result = loop {
        let chunk = tokio::select! {
            _ = ctx.stop.cancelled() => break Ok(()),
            _ = lost.cancelled() => break Ok(()),
            chunk = tokio::time::timeout(patience, resp.chunk()) => chunk,
        };
        match chunk {
            Ok(Ok(Some(bytes))) => out.buffer.extend_from_slice(&bytes),
            Ok(Ok(None)) => break Ok(()),
            Ok(Err(e)) => break Err(e.into()),
            Err(_) => break Err(EngineError::Network { msg: "no data received".into() }),
        }
        if out.buffer.len() >= WRITE_BYTES || last_write.elapsed() >= WRITE_INTERVAL {
            if !out.write(ctx, idx, worker).await? {
                break Ok(());
            }
            last_write = Instant::now();
        }
    };
    out.write(ctx, idx, worker).await?;
    result
}

/// Reports progress and saves it until aborted by its `DropGuard`. It never returns,
/// which the never type states in the signature.
async fn monitor(ctx: Arc<Ctx>) -> ! {
    let mut tick = tokio::time::interval(PROGRESS_INTERVAL);
    tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
    let mut last_bytes = lock(&ctx.ranges).downloaded();
    let mut last_time = Instant::now();
    let mut last_save = (last_bytes, Instant::now());
    let mut speed = None;
    loop {
        tick.tick().await;
        let bytes = lock(&ctx.ranges).downloaded();
        speed = smooth_speed(speed, bytes - last_bytes, last_time.elapsed());
        let shown = speed.unwrap_or(0.0) as u64;
        ctx.speed.store(shown, Ordering::Relaxed);
        ctx.report(bytes, shown);
        (last_bytes, last_time) = (bytes, Instant::now());
        if bytes != last_save.0 && last_save.1.elapsed() >= PERSIST_INTERVAL {
            // A failed save is retried on the next tick; the final save after the workers reports errors.
            if ctx.persist().await.is_ok() {
                last_save = (bytes, Instant::now());
            }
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

/// Saved state is only usable if the partial file is still there at full size.
async fn part_matches(part: &Path, total: u64) -> bool {
    tokio::fs::metadata(part).await.is_ok_and(|m| m.len() == total)
}

async fn finish(part: &Path, dest: &Path) -> Result<(), EngineError> {
    tokio::fs::OpenOptions::new().write(true).open(part).await?.sync_all().await?;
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
