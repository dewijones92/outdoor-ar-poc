package com.dewijones.outdoorar.ar.arcore

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.ar.core.RecordingConfig
import com.google.ar.core.Session
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PreparedRecording(
    val file: File,
    val uri: Uri,
    val displayName: String,
)

class ArCoreDatasetManager(
    private val context: Context,
) {
    fun prepareNewRecording(): Result<PreparedRecording> =
        runCatching {
            val dir =
                context.getExternalFilesDir(DATASETS_DIR_NAME)
                    ?: File(context.filesDir, DATASETS_DIR_NAME)
            if (!dir.exists() && !dir.mkdirs()) {
                error("Unable to create dataset directory ${dir.absolutePath}")
            }
            val timestamp = SimpleDateFormat(FILENAME_TIMESTAMP_PATTERN, Locale.US).format(Date())
            val fileName = "arcore_$timestamp.mp4"
            val outputFile = File(dir, fileName)
            PreparedRecording(
                file = outputFile,
                uri = Uri.fromFile(outputFile),
                displayName = fileName,
            )
        }

    fun buildRecordingConfig(
        session: Session,
        datasetUri: Uri,
    ): RecordingConfig =
        RecordingConfig(session)
            .setMp4DatasetUri(datasetUri)
            .setAutoStopOnPause(true)

    fun resolveDisplayName(uri: Uri): String {
        val queried =
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                }
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "ARCore Dataset"
    }

    companion object {
        const val DATASETS_DIR_NAME = "arcore_datasets"
        private const val FILENAME_TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss"
    }
}
