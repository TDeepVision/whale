# Performance notes (measured on a Galaxy S24 Ultra, Android 17, One UI 9)

## Where the time went
Looking up a YouTube video with yt-dlp took about 11 to 15 s:
- ~2 s: starting Python and loading yt-dlp (fixed cost, a separate process per call).
- ~8 s: downloading YouTube's 2.5 MB player script and solving its JavaScript challenge with QuickJS.
  The library passes `--no-cache-dir`, so nothing was reused between calls.
- A second full extraction happened again when the download started (another 10 s delay after choosing a format).

Alternatives measured: `player_client=android_vr` takes 3 s but returns only a handful of formats (no 4K).
`ios`, `tv`, `web_safari` failed (SABR / PO token). No faster client keeps full quality.

## What whale does about it
1. **Prefetch**: the lookup starts 0.7 s after a link stops changing (`DownloadViewModel.schedulePrefetch`),
   so the formats are ready when Download is tapped. Setting: "Prepare links automatically".
2. **Reuse**: `MediaInfoFetcher` shares running/finished lookups per link (LRU of 8, 20 min TTL) and saves the
   raw JSON; the download runs `--load-info-json` so yt-dlp skips extraction. If the saved links expired
   (HTTP 403/410) the download retries once from the URL.
3. **Cache dir**: `--cache-dir` points yt-dlp at an app cache folder.
4. **Less UI churn**: progress updates at most every 250 ms, one notification update per percent, the service
   notification only changes when the number of active downloads changes.

Result: a 360p YouTube download starts ~1.6 s after choosing the format and finishes ~4 s after (download 1.3 s,
SponsorBlock cut and metadata included). Cold start ~150 ms; scrolling 0.7 to 0.9 % dropped frames.

## Large and 4K YouTube streams (measured on the PC, same urllib-only yt-dlp stack, 2026-12-01)
They go through yt-dlp, not the Rust engine. YouTube paces one connection, and `--concurrent-fragments` does nothing
for its plain `https` streams. `RangeFragments` rewrites the saved lookup so the chosen streams are fetched in 10 MiB
pieces over `concurrentFragments` connections (byte-identical result, checked with sha256).

| 4K AV1, 27 GB | Average | Per-second range |
|---|---|---|
| 1 connection (before) | 9.4 to 9.6 MB/s | 4 to 16 MB/s |
| 4 connections | 27.8 MB/s | 15 to 38 MB/s |
| 8 connections (default) | 32.9 MB/s | 19 to 44 MB/s |

Phone (Galaxy S24 Ultra, debug build, Wi-Fi, 2026-12-02; first 25 to 45 s of each):

| Video | 1 connection | 8 connections |
|---|---|---|
| `UsVsQaV7z5k` 4K HDR | 6.4 MB/s (2 to 10) | 35.2 MB/s (21 to 45) |
| `2GSbgmzNxPA` 4K | 23.1 MB/s (12 to 31) | 35.1 MB/s (12 to 45) |
| `NNS5Piu-EII` 4K HDR | 28.7 MB/s (2 to 33) | 36.4 MB/s (26 to 48) |

- A popular 0.9 GB 4K video already filled the link (~37 MB/s) with one connection; there the parallel path gains nothing.
- yt-dlp restarts its speed measurement at every 10 MiB piece, so its number swung between 0.7 and 73 MB/s while the
  transfer was steady. `ProgressSmoother` shows a 4 s average instead.
- Not used for audio, clips, aria2c, a speed limit, or a single connection. If pieces fail, the plain download runs.
- Changing quality or codec after the link was looked up picks the formats again from the saved lookup: one more yt-dlp
  start (about 2 s on the phone), no new extraction.

## Measuring
- Debug builds log timings under the tag `WhalePerf`.
- Debug builds include `BenchReceiver` to time yt-dlp variants over adb:
  `adb shell am broadcast -f 32 -n com.tdeepvision.whale.debug/com.whale.app.debug.BenchReceiver --es url URL --es args "-a|-b" --es label NAME --ei repeat 2`
  (use `--es url none` with `--load-info-json` to time only the download).
- Judge smoothness on the **release** build (`assembleRelease`, signed with the debug key until a real keystore exists).
  Debug builds are much slower.
