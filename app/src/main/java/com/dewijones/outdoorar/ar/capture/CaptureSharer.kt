package com.dewijones.outdoorar.ar.capture

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object CaptureSharer {
    fun shareBundle(
        context: Context,
        zipFile: File,
        subject: String = "Outdoor AR PoC Field Capture",
    ): Result<Unit> =
        runCatching {
            require(zipFile.isFile) { "Capture bundle file does not exist: ${zipFile.name}" }
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, zipFile)
            val sendIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TITLE, zipFile.name)
                    clipData = ClipData.newRawUri(zipFile.name, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            val chooser =
                Intent.createChooser(sendIntent, "Share field capture bundle").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(chooser)
        }
}
