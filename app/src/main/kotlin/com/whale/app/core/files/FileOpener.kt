package com.whale.app.core.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.whale.app.core.download.ExportedFile
import java.io.File

object FileOpener {
    /** An intent that opens [file] in a viewer app, or null when the file no longer exists. */
    fun viewIntent(context: Context, file: ExportedFile): Intent? {
        val uri = uriOf(context, file.location) ?: return null
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, file.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun uriOf(context: Context, location: String): Uri? =
        if (location.startsWith("content://")) {
            Uri.parse(location)
        } else {
            File(location).takeIf { it.exists() }
                ?.let { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
        }
}
