//! End-to-end tests through the public `DownloadEngine` API against a tiny in-process HTTP server.
//! No network access, no mock-server crate.

use super::*;
use std::net::SocketAddr;
use std::time::Instant;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, TcpStream};

static NEXT_DIR: AtomicU64 = AtomicU64::new(0);

/// A fresh, empty directory per test.
pub(crate) fn temp_dir(tag: &str) -> PathBuf {
    let n = NEXT_DIR.fetch_add(1, Ordering::Relaxed);
    let dir = std::env::temp_dir().join(format!("whale-rust-{tag}-{}-{n}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    std::fs::create_dir_all(&dir).unwrap();
    dir
}

struct Conf {
    honor_ranges: bool,
    /// Lies: answers 206 to the probe (`bytes=0-…`) but 200 to every other range.
    ranges_only_from_zero: bool,
    send_length: bool,
    content_type: &'static str,
    etag: Mutex<String>,
    /// Closes the connection once after this many body bytes in total (0 = never).
    drop_once_after: AtomicU64,
    /// Sends headers, then never sends the body.
    stall: AtomicBool,
    piece_delay_ms: u64,
    /// Delay per piece for the first ranged request only: one slow connection among fast ones.
    slow_first_ms: AtomicU64,
    /// Answers 429 to a ranged request while this many others are being served (0 = no limit).
    max_active: u64,
    active: AtomicU64,
    /// Answers 429 to every ranged request until then.
    refuse_until: Option<Instant>,
    /// Seconds in the `Retry-After` header of a 429.
    retry_after: u64,
    /// How many requests got a 429.
    refused: AtomicU64,
    /// Serves many requests over one connection, like a real server.
    keep_alive: bool,
    connections: AtomicU64,
    /// The first ranged request sends one piece and then stays silent.
    hang_first: AtomicBool,
    /// Every connection is closed, and new ones get no answer, until then.
    offline_until: Mutex<Option<Instant>>,
    /// Links that contain this answer 403, like an expired link of a media site.
    expired: Mutex<Option<&'static str>>,
    /// Requests without this `cookie` header answer 403.
    cookie: Option<&'static str>,
    /// The longest range asked for.
    longest: AtomicU64,
    /// Waits this long before it answers a ranged request.
    think_ms: u64,
}

impl Default for Conf {
    fn default() -> Self {
        Self {
            honor_ranges: true,
            ranges_only_from_zero: false,
            send_length: true,
            content_type: "application/octet-stream",
            etag: Mutex::new("\"v1\"".into()),
            drop_once_after: AtomicU64::new(0),
            stall: AtomicBool::new(false),
            piece_delay_ms: 0,
            slow_first_ms: AtomicU64::new(0),
            max_active: 0,
            active: AtomicU64::new(0),
            refuse_until: None,
            retry_after: 0,
            refused: AtomicU64::new(0),
            keep_alive: false,
            connections: AtomicU64::new(0),
            hang_first: AtomicBool::new(false),
            offline_until: Mutex::new(None),
            expired: Mutex::new(None),
            cookie: None,
            longest: AtomicU64::new(0),
            think_ms: 0,
        }
    }
}

struct Server {
    addr: SocketAddr,
    conf: Arc<Conf>,
    /// Body bytes written to sockets so far.
    served: Arc<AtomicU64>,
}

impl Server {
    async fn start(body: Arc<Vec<u8>>, conf: Conf) -> Self {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let (conf, served) = (Arc::new(conf), Arc::new(AtomicU64::new(0)));
        let (c, s) = (conf.clone(), served.clone());
        tokio::spawn(async move {
            loop {
                let (sock, _) = listener.accept().await.unwrap();
                tokio::spawn(serve(sock, body.clone(), c.clone(), s.clone()));
            }
        });
        Self { addr, conf, served }
    }

    fn url(&self) -> String {
        format!("http://{}/files/test%20file.bin", self.addr)
    }
}

async fn serve(mut sock: TcpStream, body: Arc<Vec<u8>>, conf: Arc<Conf>, served: Arc<AtomicU64>) {
    conf.connections.fetch_add(1, Ordering::SeqCst);
    while answer(&mut sock, &body, &conf, &served).await && conf.keep_alive {}
}

/// Answers one request; false when the connection has to be closed.
async fn answer(sock: &mut TcpStream, body: &[u8], conf: &Arc<Conf>, served: &AtomicU64) -> bool {
    let mut head = Vec::new();
    let mut buf = [0u8; 1024];
    while !head.windows(4).any(|w| w == b"\r\n\r\n") {
        match sock.read(&mut buf).await {
            Ok(0) | Err(_) => return false,
            Ok(n) => head.extend_from_slice(&buf[..n]),
        }
    }
    let offline = || conf.offline_until.lock().unwrap().is_some_and(|until| Instant::now() < until);
    if offline() {
        return false;
    }
    let head = String::from_utf8_lossy(&head).to_ascii_lowercase();
    let get = |name: &str| {
        head.lines()
            .find_map(|l| l.strip_prefix(name).and_then(|v| v.strip_prefix(':')).map(|v| v.trim().to_string()))
    };
    let expired = conf.expired.lock().unwrap().is_some_and(|part| head.lines().next().unwrap_or("").contains(part));
    if expired || conf.cookie.is_some_and(|cookie| get("cookie").as_deref() != Some(cookie)) {
        let _ = sock.write_all(b"HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").await;
        return false;
    }
    let len = body.len() as u64;
    let etag = conf.etag.lock().unwrap().clone();
    let range = get("range").and_then(|r| {
        let (a, b) = r.strip_prefix("bytes=")?.split_once('-')?;
        let a: u64 = a.parse().ok()?;
        let b: u64 = if b.is_empty() { len - 1 } else { b.parse().ok()? };
        Some((a, b.min(len - 1)))
    });
    let if_range_ok = get("if-range").is_none_or(|v| v == etag.to_ascii_lowercase());
    let use_range = conf.honor_ranges
        && if_range_ok
        && range.is_some_and(|(a, _)| !conf.ranges_only_from_zero || a == 0);
    let (status, start, end) = match range {
        Some((a, b)) if use_range => ("206 Partial Content", a, b),
        _ => ("200 OK", 0, len - 1),
    };
    let is_probe = start == 0 && end == 0;
    if use_range {
        conf.longest.fetch_max(end - start + 1, Ordering::SeqCst);
    }
    let _active = std::mem::DropGuard::new(conf.clone(), |c| {
        c.active.fetch_sub(1, Ordering::SeqCst);
    });
    let others = conf.active.fetch_add(1, Ordering::SeqCst);
    let blocked = conf.refuse_until.is_some_and(|until| Instant::now() < until);
    if !is_probe && (blocked || (conf.max_active > 0 && others >= conf.max_active)) {
        conf.refused.fetch_add(1, Ordering::SeqCst);
        let after = conf.retry_after;
        let resp = format!("HTTP/1.1 429 Too Many Requests\r\nRetry-After: {after}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");
        let _ = sock.write_all(resp.as_bytes()).await;
        return false;
    }
    if !is_probe {
        tokio::time::sleep(Duration::from_millis(conf.think_ms)).await;
    }
    let mut resp = format!(
        "HTTP/1.1 {status}\r\nContent-Type: {}\r\nETag: {etag}\r\nConnection: {}\r\n",
        conf.content_type,
        if conf.keep_alive { "keep-alive" } else { "close" }
    );
    if conf.send_length {
        resp += &format!("Content-Length: {}\r\n", end - start + 1);
    }
    if use_range {
        resp += &format!("Content-Range: bytes {start}-{end}/{len}\r\n");
    }
    resp += "\r\n";
    if sock.write_all(resp.as_bytes()).await.is_err() {
        return false;
    }
    if conf.stall.load(Ordering::SeqCst) {
        tokio::time::sleep(Duration::from_secs(3600)).await;
        return false;
    }
    let delay = if is_probe { 0 } else { conf.piece_delay_ms + conf.slow_first_ms.swap(0, Ordering::SeqCst) };
    let (mut pos, end) = (start as usize, end as usize + 1);
    while pos < end {
        let n = (end - pos).min(16 * 1024);
        let limit = conf.drop_once_after.load(Ordering::SeqCst);
        if limit > 0
            && served.load(Ordering::SeqCst) + n as u64 >= limit
            && conf.drop_once_after.compare_exchange(limit, 0, Ordering::SeqCst, Ordering::SeqCst).is_ok()
        {
            return false; // drops the socket mid-body
        }
        if offline() || sock.write_all(&body[pos..pos + n]).await.is_err() {
            return false;
        }
        served.fetch_add(n as u64, Ordering::SeqCst);
        pos += n;
        if !is_probe && conf.hang_first.swap(false, Ordering::SeqCst) {
            tokio::time::sleep(Duration::from_secs(3600)).await;
        }
        if delay > 0 {
            tokio::time::sleep(Duration::from_millis(delay)).await;
        }
    }
    true
}

#[derive(Default)]
struct Recorder {
    calls: AtomicU64,
}

impl DownloadObserver for Recorder {
    fn on_progress(&self, _: String, _: u64, _: Option<u64>, _: u64) -> Result<(), ObserverError> {
        self.calls.fetch_add(1, Ordering::Relaxed);
        Ok(())
    }
}

fn body(len: usize) -> Arc<Vec<u8>> {
    Arc::new((0..len).map(|i| (i * 31 % 251) as u8).collect())
}

fn engine(dir: &Path) -> Arc<DownloadEngine> {
    DownloadEngine::new(dir.join("state").to_string_lossy().into_owned(), "whale-test".into()).unwrap()
}

fn out_dir(dir: &Path) -> String {
    dir.join("out").to_string_lossy().into_owned()
}

async fn download(
    engine: &Arc<DownloadEngine>,
    server: &Server,
    dir: &Path,
    connections: u8,
    observer: Arc<Recorder>,
) -> Result<DownloadOutcome, EngineError> {
    engine.download("t1".into(), server.url(), RequestSpec::default(), out_dir(dir), "f.bin".into(), connections, observer).await
}

/// Like [`download`], with another link or other request options for the same task.
async fn download_from(
    engine: &Arc<DownloadEngine>,
    url: String,
    request: RequestSpec,
    dir: &Path,
    connections: u8,
) -> Result<DownloadOutcome, EngineError> {
    engine.download("t1".into(), url, request, out_dir(dir), "f.bin".into(), connections, Arc::new(Recorder::default())).await
}

/// Starts a download in the background, pauses it after `after`, and returns the outcome.
async fn download_then_pause(engine: &Arc<DownloadEngine>, server: &Server, dir: &Path, after: Duration) -> DownloadOutcome {
    let (e, url, out) = (engine.clone(), server.url(), out_dir(dir));
    let handle = tokio::spawn(async move {
        e.download("t1".into(), url, RequestSpec::default(), out, "f.bin".into(), 4, Arc::new(Recorder::default())).await
    });
    tokio::time::sleep(after).await;
    engine.pause("t1".into());
    tokio::time::timeout(Duration::from_secs(2), handle).await.expect("pause took too long").unwrap().unwrap()
}

fn assert_file(dir: &Path, expected: &[u8]) {
    let path = dir.join("out").join("f.bin");
    assert!(std::fs::read(&path).unwrap() == expected, "content differs");
    assert!(!dir.join("out").join("f.bin.part").exists());
}

#[tokio::test(flavor = "multi_thread")]
async fn multi_chunk_download_is_byte_identical() {
    let dir = temp_dir("multi");
    let data = body(12 * 1024 * 1024 + 123);
    let server = Server::start(data.clone(), Conf::default()).await;
    let engine = engine(&dir);
    let observer = Arc::new(Recorder::default());
    let outcome = download(&engine, &server, &dir, 4, observer.clone()).await.unwrap();
    let DownloadOutcome::Completed { path } = outcome else { panic!("{outcome:?}") };
    assert!(path.ends_with("f.bin"));
    assert_file(&dir, &data);
    assert!(observer.calls.load(Ordering::Relaxed) >= 1, "final progress is always reported");
    assert!(engine.list_resumable().unwrap().is_empty());
}

#[tokio::test(flavor = "multi_thread")]
async fn server_ignoring_ranges_never_completes_a_corrupt_file() {
    let dir = temp_dir("lying");
    let conf = Conf { ranges_only_from_zero: true, ..Conf::default() };
    let server = Server::start(body(12 * 1024 * 1024), conf).await;
    let err = download(&engine(&dir), &server, &dir, 4, Arc::default()).await.unwrap_err();
    assert!(matches!(err, EngineError::RangeNotHonored), "{err:?}");
    assert!(!dir.join("out").join("f.bin").exists());
}

#[tokio::test(flavor = "multi_thread")]
async fn unknown_size_uses_one_connection() {
    let dir = temp_dir("nolen");
    let data = body(700_000);
    let conf = Conf { honor_ranges: false, send_length: false, ..Conf::default() };
    let server = Server::start(data.clone(), conf).await;
    let outcome = download(&engine(&dir), &server, &dir, 8, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
}

#[tokio::test(flavor = "multi_thread")]
async fn pause_survives_restart_and_resumes_only_missing_bytes() {
    let dir = temp_dir("resume");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 5, ..Conf::default() }).await;

    let first = engine(&dir);
    assert_eq!(download_then_pause(&first, &server, &dir, Duration::from_millis(300)).await, DownloadOutcome::Paused);
    drop(first); // simulates the app being killed

    let second = engine(&dir);
    let saved = second.list_resumable().unwrap();
    assert_eq!(saved.len(), 1);
    // Closed connections may still take a last piece.
    tokio::time::sleep(Duration::from_millis(200)).await;
    let done_before = saved[0].downloaded;
    assert!(done_before > 0 && done_before < data.len() as u64, "{done_before}");

    let served_before = server.served.load(Ordering::SeqCst);
    let outcome = download(&second, &server, &dir, 4, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    let fetched = server.served.load(Ordering::SeqCst) - served_before;
    assert_eq!(fetched, data.len() as u64 - done_before, "resume must fetch exactly the missing bytes");
    assert!(second.list_resumable().unwrap().is_empty());
}

#[tokio::test(flavor = "multi_thread")]
async fn dropped_connection_is_retried_from_its_offset() {
    let dir = temp_dir("drop");
    let data = body(12 * 1024 * 1024);
    let conf = Conf { drop_once_after: AtomicU64::new(1_000_000), ..Conf::default() };
    let server = Server::start(data.clone(), conf).await;
    let outcome = download(&engine(&dir), &server, &dir, 2, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    assert_eq!(server.conf.drop_once_after.load(Ordering::SeqCst), 0, "the drop really happened");
}

/// Some servers allow only a few connections per client and answer 429 to the rest.
#[tokio::test(flavor = "multi_thread")]
async fn a_connection_limit_slows_the_download_but_does_not_fail_it() {
    let dir = temp_dir("limit");
    let data = body(24 * 1024 * 1024 + 5);
    // Each 1.5 MiB chunk takes over a second, so the refused connections run out of retries long before the end.
    let server = Server::start(data.clone(), Conf { max_active: 2, piece_delay_ms: 1, ..Conf::default() }).await;
    let outcome = download(&engine(&dir), &server, &dir, 16, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
}

#[tokio::test(flavor = "multi_thread")]
async fn the_last_connection_waits_as_long_as_the_server_asks() {
    let dir = temp_dir("refused");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { refuse_until: Some(Instant::now() + Duration::from_millis(2500)), retry_after: 3, ..Conf::default() }).await;
    let outcome = download(&engine(&dir), &server, &dir, 4, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_eq!(server.conf.refused.load(Ordering::SeqCst), 4, "nobody asks again before the time is up");
    assert_file(&dir, &data);
}

#[tokio::test(flavor = "multi_thread")]
async fn changed_file_on_resume_is_detected_and_discard_forgets_it() {
    let dir = temp_dir("etag");
    let server = Server::start(body(12 * 1024 * 1024), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let engine = engine(&dir);
    assert_eq!(download_then_pause(&engine, &server, &dir, Duration::from_millis(200)).await, DownloadOutcome::Paused);

    *server.conf.etag.lock().unwrap() = "\"v2\"".into();
    let err = download(&engine, &server, &dir, 4, Arc::default()).await.unwrap_err();
    assert!(matches!(err, EngineError::ResourceChanged), "{err:?}");

    engine.discard("t1".into()).await.unwrap();
    assert!(engine.list_resumable().unwrap().is_empty());
}

#[tokio::test(flavor = "multi_thread")]
async fn pause_works_on_a_stalled_connection() {
    let dir = temp_dir("stall");
    let server = Server::start(body(12 * 1024 * 1024), Conf::default()).await;
    server.conf.stall.store(true, Ordering::SeqCst);
    let engine = engine(&dir);
    // download_then_pause fails the test if pausing takes longer than 2 s (read timeout is 30 s).
    assert_eq!(download_then_pause(&engine, &server, &dir, Duration::from_millis(300)).await, DownloadOutcome::Paused);
}

#[tokio::test(flavor = "multi_thread")]
async fn second_download_of_a_running_task_is_rejected() {
    let dir = temp_dir("twice");
    let server = Server::start(body(12 * 1024 * 1024), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let engine = engine(&dir);
    let (e, url, out) = (engine.clone(), server.url(), out_dir(&dir));
    let first = tokio::spawn(async move { e.download("t1".into(), url, RequestSpec::default(), out, "f.bin".into(), 2, Arc::new(Recorder::default())).await });
    tokio::time::sleep(Duration::from_millis(100)).await;
    let err = download(&engine, &server, &dir, 2, Arc::default()).await.unwrap_err();
    assert!(matches!(err, EngineError::AlreadyRunning), "{err:?}");
    engine.pause("t1".into());
    assert_eq!(first.await.unwrap().unwrap(), DownloadOutcome::Paused);
}

#[tokio::test(flavor = "multi_thread")]
async fn probe_classifies_links() {
    let dir = temp_dir("probe");
    let engine = engine(&dir);
    for (content_type, direct) in [
        ("video/mp4", true),
        ("text/html; charset=utf-8", false),
        ("application/vnd.apple.mpegurl", false),
        ("application/dash+xml", false),
    ] {
        let server = Server::start(body(1000), Conf { content_type, ..Conf::default() }).await;
        let probe = engine.probe(server.url()).await.unwrap();
        assert_eq!(probe.is_direct_file, direct, "{content_type}");
        assert_eq!(probe.total_bytes, Some(1000));
        assert!(probe.supports_range);
        assert_eq!(probe.file_name, "test file.bin");
    }
}

#[tokio::test(flavor = "multi_thread")]
async fn dropping_the_future_pauses_and_keeps_progress() {
    let dir = temp_dir("dropfut");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let engine = engine(&dir);
    // What a cancelled Kotlin coroutine does: UniFFI drops the future mid-download.
    let dropped = tokio::time::timeout(
        Duration::from_millis(300),
        download(&engine, &server, &dir, 4, Arc::default()),
    )
    .await;
    assert!(dropped.is_err(), "download should still have been running");
    // The spawned task winds down on its own and unregisters itself.
    let deadline = Instant::now() + Duration::from_secs(2);
    while lock(&engine.active).contains_key("t1") {
        assert!(Instant::now() < deadline, "task never stopped after its future was dropped");
        tokio::time::sleep(Duration::from_millis(10)).await;
    }
    let saved = engine.list_resumable().unwrap();
    assert!(saved.len() == 1 && saved[0].downloaded > 0, "{saved:?}");
    let outcome = download(&engine, &server, &dir, 4, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
}

/// Records every progress callback so speed and steadiness can be checked.
#[derive(Default)]
struct SpeedLog(Mutex<Vec<(Instant, u64, u64)>>);

impl DownloadObserver for SpeedLog {
    fn on_progress(&self, _: String, downloaded: u64, _: Option<u64>, speed_bps: u64) -> Result<(), ObserverError> {
        self.0.lock().unwrap().push((Instant::now(), downloaded, speed_bps));
        Ok(())
    }
}

/// Measures the engine's own ceiling: `cargo test --release -- --ignored --nocapture throughput`.
#[tokio::test(flavor = "multi_thread")]
#[ignore = "benchmark"]
async fn throughput_on_localhost() {
    let data = body(1024 * 1024 * 1024);
    for connections in [1, 4, 8, 8, 8] {
        let dir = temp_dir("bench");
        let server = Server::start(data.clone(), Conf::default()).await;
        let log = Arc::new(SpeedLog::default());
        let start = Instant::now();
        engine(&dir)
            .download("t1".into(), server.url(), RequestSpec::default(), out_dir(&dir), "f.bin".into(), connections, log.clone())
            .await
            .unwrap();
        let secs = start.elapsed().as_secs_f64();
        let shown: Vec<f64> = log.0.lock().unwrap().iter().map(|s| s.2 as f64 / 1e6).filter(|s| *s > 0.0).collect();
        let mean = shown.iter().sum::<f64>() / shown.len() as f64;
        let cv = (shown.iter().map(|s| (s - mean).powi(2)).sum::<f64>() / shown.len() as f64).sqrt() / mean;
        println!("connections={connections}: {:.0} MB/s, shown-speed cv {cv:.2} over {} ticks", data.len() as f64 / 1e6 / secs, shown.len());
        assert_file(&dir, &data);
        let _ = std::fs::remove_dir_all(&dir);
    }
}

/// Old saved state may hold any number of chunks; a smaller connection count must still finish all of them.
#[tokio::test(flavor = "multi_thread")]
async fn queued_chunks_complete_and_resume_with_fewer_connections() {
    let dir = temp_dir("queue");
    let data = body(40 * 1024 * 1024 + 7);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 1, ..Conf::default() }).await;
    let engine = engine(&dir);
    assert_eq!(download_then_pause(&engine, &server, &dir, Duration::from_millis(400)).await, DownloadOutcome::Paused);
    let done_before = engine.list_resumable().unwrap()[0].downloaded;
    // Closed connections may still take a last piece.
    tokio::time::sleep(Duration::from_millis(200)).await;
    let served_before = server.served.load(Ordering::SeqCst);

    let outcome = download(&engine, &server, &dir, 2, Arc::default()).await.unwrap();

    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    assert_eq!(server.served.load(Ordering::SeqCst) - served_before, data.len() as u64 - done_before);
}

#[tokio::test(flavor = "multi_thread")]
async fn a_silent_connection_is_replaced_before_it_holds_up_the_end() {
    let dir = temp_dir("hang");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { hang_first: AtomicBool::new(true), ..Conf::default() }).await;
    let start = Instant::now();
    let outcome = download(&engine(&dir), &server, &dir, 4, Arc::default()).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    assert!(start.elapsed() < Duration::from_secs(8), "{:?}", start.elapsed());
}

#[tokio::test(flavor = "multi_thread")]
async fn a_lost_network_is_waited_out() {
    let dir = temp_dir("offline");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let conf = server.conf.clone();
    let start = Instant::now();
    let cut = tokio::spawn(async move {
        tokio::time::sleep(Duration::from_millis(300)).await;
        // Longer than the 1 + 2 + 4 s that three retries take.
        *conf.offline_until.lock().unwrap() = Some(Instant::now() + Duration::from_secs(9));
    });
    let outcome = download(&engine(&dir), &server, &dir, 4, Arc::default()).await.unwrap();
    cut.await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    assert!(start.elapsed() > Duration::from_secs(9), "the outage must hit the download");
}

/// Idle workers take over quiet ranges; that must not cut off a server that only needs its time.
#[tokio::test(flavor = "multi_thread")]
async fn a_server_slow_to_answer_is_not_interrupted_for_ever() {
    let dir = temp_dir("think");
    let data = body(1024 * 1024);
    let server = Server::start(data.clone(), Conf { think_ms: 7_000, ..Conf::default() }).await;
    let outcome = tokio::time::timeout(Duration::from_secs(40), download(&engine(&dir), &server, &dir, 8, Arc::default())).await;
    assert!(matches!(outcome, Ok(Ok(DownloadOutcome::Completed { .. }))), "{outcome:?}");
    assert_file(&dir, &data);
}

#[tokio::test(flavor = "multi_thread")]
async fn a_server_that_never_answers_fails_the_download() {
    let dir = temp_dir("mute");
    let server = Server::start(body(1024 * 1024), Conf { think_ms: 3_600_000, ..Conf::default() }).await;
    let outcome = tokio::time::timeout(Duration::from_secs(40), download(&engine(&dir), &server, &dir, 8, Arc::default())).await;
    assert!(matches!(outcome, Ok(Err(EngineError::Network { .. }))), "{outcome:?}");
}

/// Splitting a range cuts off a response whose bytes are already on their way, which costs a small file half its size again.
#[tokio::test(flavor = "multi_thread")]
async fn a_small_file_uses_one_connection_and_no_extra_data() {
    let dir = temp_dir("small");
    let data = body(10 * 1024 * 1024 - 1);
    let server = Server::start(data.clone(), Conf::default()).await;
    download(&engine(&dir), &server, &dir, 8, Arc::default()).await.unwrap();
    assert_file(&dir, &data);
    assert_eq!(server.conf.connections.load(Ordering::SeqCst), 2, "the probe and one download");
    assert!(server.served.load(Ordering::SeqCst) <= data.len() as u64 + 1);

    let dir = temp_dir("not_small");
    let data = body(10 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf::default()).await;
    download(&engine(&dir), &server, &dir, 8, Arc::default()).await.unwrap();
    assert_file(&dir, &data);
    assert!(server.conf.connections.load(Ordering::SeqCst) > 2);
}

/// Links of media sites expire. The next link to the same file must not start from zero.
#[tokio::test(flavor = "multi_thread")]
async fn an_expired_link_keeps_its_progress_for_the_next_link() {
    let dir = temp_dir("expired");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let engine = engine(&dir);
    let link = |sig: &str| format!("{}?sig={sig}", server.url());
    let (e, old, d) = (engine.clone(), link("old"), dir.clone());
    let first = tokio::spawn(async move { download_from(&e, old, RequestSpec::default(), &d, 4).await });
    tokio::time::sleep(Duration::from_millis(300)).await;
    engine.pause("t1".into());
    assert_eq!(first.await.unwrap().unwrap(), DownloadOutcome::Paused);
    let saved = engine.list_resumable().unwrap()[0].downloaded;
    assert!(saved > 0);

    *server.conf.expired.lock().unwrap() = Some("sig=old");
    let error = download_from(&engine, link("old"), RequestSpec::default(), &dir, 4).await.unwrap_err();
    assert!(matches!(error, EngineError::Http { status: 403 }), "{error:?}");
    assert_eq!(engine.list_resumable().unwrap()[0].downloaded, saved);

    tokio::time::sleep(Duration::from_millis(200)).await;
    let served = server.served.load(Ordering::SeqCst);
    let outcome = download_from(&engine, link("new"), RequestSpec::default(), &dir, 1).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    let fetched = server.served.load(Ordering::SeqCst) - served;
    assert_eq!(fetched, data.len() as u64 - saved + 1, "the missing bytes and the one of the probe");
}

#[tokio::test(flavor = "multi_thread")]
async fn a_new_link_to_another_file_starts_over() {
    let dir = temp_dir("otherfile");
    let data = body(12 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { piece_delay_ms: 5, ..Conf::default() }).await;
    let engine = engine(&dir);
    assert_eq!(download_then_pause(&engine, &server, &dir, Duration::from_millis(200)).await, DownloadOutcome::Paused);
    let other: Arc<Vec<u8>> = Arc::new(data.iter().map(|b| b ^ 0xff).collect());
    let second = Server::start(other.clone(), Conf { etag: Mutex::new("\"v2\"".into()), ..Conf::default() }).await;
    download(&engine, &second, &dir, 4, Arc::default()).await.unwrap();
    assert_file(&dir, &other);
}

#[tokio::test(flavor = "multi_thread")]
async fn requests_carry_the_given_headers_stay_short_and_reuse_connections() {
    let dir = temp_dir("headers");
    let data = body(24 * 1024 * 1024);
    let server = Server::start(data.clone(), Conf { keep_alive: true, cookie: Some("token=abc"), ..Conf::default() }).await;
    let engine = engine(&dir);
    let error = download_from(&engine, server.url(), RequestSpec::default(), &dir, 4).await.unwrap_err();
    assert!(matches!(error, EngineError::Http { status: 403 }), "{error:?}");

    let headers = HashMap::from([("Cookie".into(), "token=abc".into()), ("Range".into(), "bytes=5-6".into()), ("bad name".into(), "x".into())]);
    let request = RequestSpec { headers, max_request_bytes: Some(1024 * 1024) };
    let before = server.conf.connections.load(Ordering::SeqCst);
    let outcome = download_from(&engine, server.url(), request, &dir, 4).await.unwrap();
    assert!(matches!(outcome, DownloadOutcome::Completed { .. }));
    assert_file(&dir, &data);
    assert_eq!(server.conf.longest.load(Ordering::SeqCst), 1024 * 1024);
    let opened = server.conf.connections.load(Ordering::SeqCst) - before;
    assert!(opened <= 10, "{opened} connections for 24 requests");
}

/// Measures how long one slow connection holds up the others (run with `--nocapture`).
#[tokio::test(flavor = "multi_thread")]
#[ignore = "benchmark"]
async fn one_slow_connection() {
    let data = body(128 * 1024 * 1024);
    let dir = temp_dir("slow");
    // Fast connections: 16 KiB per ~15 ms timer tick. The slow one needs 4 times as long.
    let conf = Conf { piece_delay_ms: 5, slow_first_ms: AtomicU64::new(50), ..Conf::default() };
    let server = Server::start(data.clone(), conf).await;
    let log = Arc::new(SpeedLog::default());
    let start = Instant::now();
    engine(&dir)
        .download("t1".into(), server.url(), RequestSpec::default(), out_dir(&dir), "f.bin".into(), 4, log.clone())
        .await
        .unwrap();
    let log = log.0.lock().unwrap();
    let peak = log.iter().map(|s| s.2).max().unwrap();
    let below_half = log.iter().filter(|s| s.2 < peak / 2).count();
    println!("took {:.1} s, {below_half} of {} ticks below half speed", start.elapsed().as_secs_f64(), log.len());
    assert_file(&dir, &data);
}
