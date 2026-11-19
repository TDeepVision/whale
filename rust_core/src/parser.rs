//! Pure header and file-name helpers. No I/O, so everything here is unit-tested directly.

use percent_encoding::percent_decode_str;

/// Longest file name we create, in bytes (Android file systems allow 255).
const MAX_NAME_BYTES: usize = 200;

/// `Content-Range: bytes <start>-<end>/<total|*>` (end inclusive).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) struct ContentRange {
    pub start: u64,
    pub end: u64,
    pub total: Option<u64>,
}

pub(crate) fn parse_content_range(value: &str) -> Option<ContentRange> {
    let rest = value.trim().strip_prefix("bytes ")?;
    let (range, total) = rest.split_once('/')?;
    let (start, end) = range.split_once('-')?;
    let start: u64 = start.trim().parse().ok()?;
    let end: u64 = end.trim().parse().ok()?;
    if end < start {
        return None;
    }
    let total = match total.trim() {
        "*" => None,
        t => {
            let t: u64 = t.parse().ok()?;
            if end >= t {
                return None;
            }
            Some(t)
        }
    };
    Some(ContentRange { start, end, total })
}

/// File name from `Content-Disposition`. Prefers RFC 5987 `filename*=UTF-8''…` over `filename="…"`.
// shortcut: splits on ';' so a quoted name containing ';' is cut; use a real parser if that shows up in practice.
pub(crate) fn filename_from_disposition(value: &str) -> Option<String> {
    let mut plain = None;
    for part in value.split(';') {
        let Some((key, val)) = part.trim().split_once('=') else { continue };
        let val = val.trim();
        match key.trim().to_ascii_lowercase().as_str() {
            "filename*" => {
                if let Some((charset, rest)) = val.split_once('\'')
                    && let Some((_lang, encoded)) = rest.split_once('\'')
                    && charset.eq_ignore_ascii_case("utf-8")
                    && let Ok(name) = percent_decode_str(encoded.trim_matches('"')).decode_utf8()
                    && !name.is_empty()
                {
                    return Some(name.into_owned());
                }
            }
            "filename" => plain = Some(val.trim_matches('"').to_string()),
            _ => {}
        }
    }
    plain.filter(|name| !name.is_empty())
}

/// Last non-empty path segment of a URL, percent-decoded.
pub(crate) fn filename_from_url(url: &reqwest::Url) -> Option<String> {
    let segment = url.path_segments()?.rev().find(|s| !s.is_empty())?;
    let name = percent_decode_str(segment).decode_utf8().ok()?;
    Some(name.into_owned())
}

/// Makes a name safe to create on Android: no path separators, reserved or control characters,
/// no leading dots (hidden files), at most [`MAX_NAME_BYTES`] bytes with the extension kept.
pub(crate) fn sanitize_file_name(name: &str) -> String {
    let cleaned: String = name
        .chars()
        .map(|c| if c.is_control() || "/\\:*?\"<>|".contains(c) { '_' } else { c })
        .collect();
    let name = cleaned.trim().trim_start_matches('.').trim();
    let name = match name.rsplit_once('.') {
        Some((stem, ext)) if name.len() > MAX_NAME_BYTES && !ext.is_empty() && ext.len() <= 16 => {
            format!("{}.{ext}", truncate_bytes(stem, MAX_NAME_BYTES - ext.len() - 1).trim_end())
        }
        _ => truncate_bytes(name, MAX_NAME_BYTES).trim_end().to_string(),
    };
    if name.is_empty() { "download".to_string() } else { name }
}

/// Links yt-dlp must handle instead: web pages and streaming playlists/manifests.
pub(crate) fn is_direct_mime(mime: Option<&str>) -> bool {
    let Some(mime) = mime else { return true };
    let mime = mime.split(';').next().unwrap_or_default().trim().to_ascii_lowercase();
    !(mime == "text/html"
        || mime == "application/xhtml+xml"
        || mime.ends_with("mpegurl")
        || mime == "application/dash+xml")
}

fn truncate_bytes(s: &str, max: usize) -> &str {
    let mut end = s.len().min(max);
    while !s.is_char_boundary(end) {
        end -= 1;
    }
    &s[..end]
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn content_range() {
        let cr = parse_content_range("bytes 0-99/1000").unwrap();
        assert_eq!(cr, ContentRange { start: 0, end: 99, total: Some(1000) });
        assert_eq!(parse_content_range("bytes 5-9/*").unwrap().total, None);
        assert!(parse_content_range("bytes 9-5/100").is_none());
        assert!(parse_content_range("bytes 0-100/100").is_none());
        assert!(parse_content_range("items 0-1/2").is_none());
        assert!(parse_content_range("bytes */100").is_none());
    }

    #[test]
    fn disposition() {
        assert_eq!(
            filename_from_disposition("attachment; filename=\"a b.zip\"").as_deref(),
            Some("a b.zip")
        );
        assert_eq!(
            filename_from_disposition("attachment; filename=\"x.zip\"; filename*=UTF-8''%D9%85%D9%84%D9%81.zip").as_deref(),
            Some("ملف.zip")
        );
        assert_eq!(filename_from_disposition("attachment; filename=plain.bin").as_deref(), Some("plain.bin"));
        assert_eq!(filename_from_disposition("inline"), None);
        assert_eq!(filename_from_disposition("attachment; filename=\"\""), None);
    }

    #[test]
    fn url_name() {
        let url = reqwest::Url::parse("https://h.example/dir/My%20File.mp4?sig=1").unwrap();
        assert_eq!(filename_from_url(&url).as_deref(), Some("My File.mp4"));
        let root = reqwest::Url::parse("https://h.example/").unwrap();
        assert_eq!(filename_from_url(&root), None);
    }

    #[test]
    fn sanitize() {
        assert_eq!(sanitize_file_name("../../etc/passwd"), "_.._etc_passwd");
        assert_eq!(sanitize_file_name("a:b*c?.txt"), "a_b_c_.txt");
        assert_eq!(sanitize_file_name("...hidden"), "hidden");
        assert_eq!(sanitize_file_name("tab\there"), "tab_here");
        assert_eq!(sanitize_file_name("  "), "download");
        let long = format!("{}.mp4", "ع".repeat(300));
        let out = sanitize_file_name(&long);
        assert!(out.len() <= MAX_NAME_BYTES && out.ends_with(".mp4"), "{out}");
    }

    #[test]
    fn direct_mime() {
        assert!(is_direct_mime(Some("video/mp4")));
        assert!(is_direct_mime(Some("application/octet-stream")));
        assert!(is_direct_mime(None));
        assert!(!is_direct_mime(Some("text/html; charset=utf-8")));
        assert!(!is_direct_mime(Some("application/vnd.apple.mpegurl")));
        assert!(!is_direct_mime(Some("audio/x-mpegURL")));
        assert!(!is_direct_mime(Some("application/dash+xml")));
    }
}
