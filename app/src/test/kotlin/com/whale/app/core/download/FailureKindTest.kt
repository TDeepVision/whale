package com.whale.app.core.download

import org.junit.Assert.assertEquals
import org.junit.Test

class FailureKindTest {
    @Test
    fun `known site errors get their own cause`() {
        mapOf(
            "ERROR: [youtube] abc: Sign in to confirm you’re not a bot. Use --cookies" to FailureKind.BotCheck,
            "ERROR: [youtube] abc: Private video. Sign in if you've been granted access" to FailureKind.LoginRequired,
            "ERROR: [youtube] abc: Sign in to confirm your age" to FailureKind.LoginRequired,
            "ERROR: [twitter] 1: NSFW tweet requires authentication" to FailureKind.LoginRequired,
            "ERROR: [TikTok] 1: This post may not be comfortable for some audiences. Log in for access" to FailureKind.Generic,
            "ERROR: [youtube] abc: Video unavailable" to FailureKind.Unavailable,
            "ERROR: [twitter] 1: No video could be found in this tweet" to FailureKind.Unavailable,
            "ERROR: unable to download video data: HTTP Error 429: Too Many Requests" to FailureKind.RateLimited,
            "ERROR: [generic] Unable to download webpage: [Errno 7] No address associated with hostname" to FailureKind.Network,
            "ERROR: Unsupported URL: https://e.com" to FailureKind.Unsupported,
            "ERROR: [youtube] abc: Requested format is not available" to FailureKind.Generic,
        ).forEach { (report, kind) -> assertEquals(report, kind, failureKindOf(report, FailureKind.Generic)) }
    }

    @Test
    fun `a warning before the error does not decide the cause`() {
        assertEquals(FailureKind.FetchInfo, failureKindOf("WARNING: read timed out\nERROR: something else", FailureKind.FetchInfo))
    }
}
