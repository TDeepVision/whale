package com.whale.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.di.ApplicationScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug builds only. Times a yt-dlp command on the device:
 * `adb shell am broadcast -n com.whale.app.debug/com.whale.app.debug.BenchReceiver
 *   --es url URL --es args "-a|-b" --es label NAME --ei repeat 2`
 * Results go to logcat under the tag WhalePerf.
 */
@AndroidEntryPoint
class BenchReceiver : BroadcastReceiver() {
    @Inject lateinit var client: YtDlpClient

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val url = intent.getStringExtra("url") ?: return
        val args = intent.getStringExtra("args").orEmpty().split('|').filter { it.isNotBlank() }
        val repeat = intent.getIntExtra("repeat", 1)
        val label = intent.getStringExtra("label") ?: "bench"
        val pending = goAsync()
        scope.launch {
            try {
                client.initialize()
                repeat(repeat) { index ->
                    val start = PerfLog.now()
                    val result = client.runCommand(if (url == "none") emptyList() else listOf(url), args, "bench-$index") { _, _ -> }
                    val json = result.getOrNull().orEmpty()
                    val heights = Regex("\"height\": (\\d+)").findAll(json).map { it.groupValues[1].toInt() }.toList()
                    val audioOnly = Regex("\"vcodec\": \"none\"").findAll(json).count()
                    val formats = Regex("\"format_id\"").findAll(json).count()
                    if (intent.getBooleanExtra("list", false) && json.isNotEmpty()) {
                        val arr = org.json.JSONObject(json).optJSONArray("formats")
                        val rows = (0 until (arr?.length() ?: 0)).map { i ->
                            val o = arr!!.getJSONObject(i)
                            "${o.optString("format_id")}/${o.optString("ext")}/${o.optInt("height")}p/${o.optString("vcodec").take(5)}/${o.optString("acodec").take(5)}"
                        }
                        PerfLog.log("FORMATS $label: " + rows.joinToString(" "))
                    }
                    PerfLog.log(
                        "BENCH $label run ${index + 1}: ${PerfLog.now() - start} ms ok=${result.isSuccess} " +
                            "chars=${json.length} formats=$formats maxHeight=${heights.maxOrNull()} audioOnly=$audioOnly " +
                            "err=${result.exceptionOrNull()?.message?.take(160)}",
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}



