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

## Measuring
- Debug builds log timings under the tag `WhalePerf`.
- Debug builds include `BenchReceiver` to time yt-dlp variants over adb:
  `adb shell am broadcast -f 32 -n com.whale.app.debug/com.whale.app.debug.BenchReceiver --es url URL --es args "-a|-b" --es label NAME --ei repeat 2`
  (use `--es url none` with `--load-info-json` to time only the download).
- Judge smoothness on the **release** build (`assembleRelease`, signed with the debug key until a real keystore exists).
  Debug builds are much slower.
