package com.whale.app.core.download

import androidx.annotation.StringRes
import com.whale.app.R

/** Why a download failed, so the UI can show a localized title that also says what to do about it. */
enum class FailureKind(@StringRes val titleRes: Int) {
    Generic(R.string.error_download),
    FetchInfo(R.string.error_fetch_info),
    AlreadyDownloaded(R.string.error_already_downloaded),
    Storage(R.string.error_storage),
    Network(R.string.error_network),
    BotCheck(R.string.error_bot_check),
    LoginRequired(R.string.error_login_required),
    RateLimited(R.string.error_rate_limited),
    Unavailable(R.string.error_unavailable),
    Unsupported(R.string.error_unsupported),
}

/** What yt-dlp and the engine print for the known causes. The first match counts, so the specific ones come first. */
private val KNOWN_FAILURES = listOf(
    FailureKind.BotCheck to listOf("not a bot"),
    FailureKind.LoginRequired to listOf(
        "private video", "video is private", "account is private", "login required", "log in to", "sign in to", "requires authentication",
        "requiring login", "members-only", "age-restricted", "confirm your age", "nsfw tweet",
    ),
    FailureKind.RateLimited to listOf("http error 429", "too many requests", "rate-limit", "rate limit", "status=429"),
    FailureKind.Unavailable to listOf(
        "video unavailable", "video is unavailable", "video is not available", "content isn't available", "not available in your", "no longer available", "has been removed", "been terminated", "no video could be found", "http error 404",
    ),
    FailureKind.Unsupported to listOf("unsupported url"),
    FailureKind.Storage to listOf("no space left", "enospc"),
    FailureKind.Network to listOf(
        "network:", "failed to resolve", "name resolution", "no address associated", "timed out", "connection refused", "connection reset", "connection aborted",
        "network is unreachable", "unable to connect",
    ),
)

/** The known cause that [report] names, or [fallback]. Only its last error counts: warnings before it can name other causes. */
fun failureKindOf(report: String, fallback: FailureKind): FailureKind {
    val text = summarizeError(report).lowercase()
    return KNOWN_FAILURES.firstOrNull { (_, marks) -> marks.any { it in text } }?.first ?: fallback
}

/** The most useful single line of a yt-dlp error: its last "ERROR:" line, else the last line. */
fun summarizeError(report: String): String {
    val lines = report.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return lines.lastOrNull { it.startsWith("ERROR", ignoreCase = true) } ?: lines.lastOrNull().orEmpty()
}
