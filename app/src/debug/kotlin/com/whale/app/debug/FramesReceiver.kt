package com.whale.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import java.io.File

/**
 * Debug builds only: extracts frames from a video with Android's own decoder, for reading reference clips.
 * `adb shell am broadcast -f 32 -n com.whale.app.debug/com.whale.app.debug.FramesReceiver --es video PATH --ei count 12`
 */
class FramesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val path = intent.getStringExtra("video") ?: return
        val count = intent.getIntExtra("count", 12).coerceAtLeast(2)
        val out = File(context.getExternalFilesDir(null), "frames").apply { deleteRecursively(); mkdirs() }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            Log.d("WhaleFrames", "duration=${durationUs / 1000} ms size=${width}x$height")
            repeat(count) { i ->
                val timeUs = if (i == count - 1) (durationUs - 120_000).coerceAtLeast(0) else durationUs * i / (count - 1)
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    File(out, "f%02d_%dms.png".format(i, timeUs / 1000)).outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
                } else {
                    Log.d("WhaleFrames", "no frame at ${timeUs / 1000} ms")
                }
            }
            Log.d("WhaleFrames", "done: ${out.list()?.size} frames in ${out.absolutePath}")
        } catch (e: Exception) {
            Log.d("WhaleFrames", "failed: $e")
        } finally {
            retriever.release()
        }
    }
}
