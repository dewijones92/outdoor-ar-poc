package com.dewijones.outdoorar.ar.capture

import android.content.Context
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object CaptureBundlePacker {
    const val CAPTURES_DIR_NAME = "field_captures"
    const val METADATA_ENTRY = "capture_metadata.json"
    const val TELEMETRY_CSV_ENTRY = "telemetry.csv"
    const val SENSOR_TRACE_ENTRY = "sensor_trace.json"
    const val ARCORE_MP4_ENTRY = "arcore_dataset.mp4"

    private const val STREAM_BUFFER_BYTES = 64 * 1024

    fun defaultCapturesDir(context: Context): File =
        context.getExternalFilesDir(CAPTURES_DIR_NAME)
            ?: File(context.filesDir, CAPTURES_DIR_NAME)

    fun packBundle(
        outputDir: File,
        metadata: CaptureMetadata,
        samples: List<CaptureFrameSample>,
        arCoreMp4File: File? = null,
        timestampUtc: String = currentUtcStamp(),
    ): Result<CaptureBundleResult> =
        runCatching {
            if (!outputDir.exists() && !outputDir.mkdirs()) {
                error("Unable to create capture directory ${outputDir.absolutePath}")
            }

            val hasMp4 = arCoreMp4File != null && arCoreMp4File.isFile && arCoreMp4File.length() > 0L
            val safeSha = metadata.buildInfo.gitSha.filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }
            val fileName = "capture_${timestampUtc}_$safeSha.zip"
            val zipFile = File(outputDir, fileName)
            val normalizedMetadata = metadata.copy(includesArCoreMp4 = hasMp4)
            val traceDoc =
                TelemetryRecorder.toSensorTraceDocument(
                    samples = samples,
                    description = "Field capture ${normalizedMetadata.buildInfo.appVersionName} ($safeSha)",
                )

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile), STREAM_BUFFER_BYTES)).use { zipOut ->
                zipOut.setLevel(Deflater.BEST_SPEED)

                zipOut.putNextEntry(ZipEntry(METADATA_ENTRY))
                zipOut.write(formatMetadataJson(normalizedMetadata).toByteArray(Charsets.UTF_8))
                zipOut.closeEntry()

                zipOut.putNextEntry(ZipEntry(TELEMETRY_CSV_ENTRY))
                TelemetryRecorder.writeCsv(samples, zipOut)
                zipOut.closeEntry()

                zipOut.putNextEntry(ZipEntry(SENSOR_TRACE_ENTRY))
                zipOut.write(SensorTraceCodec.toJson(traceDoc).toByteArray(Charsets.UTF_8))
                zipOut.closeEntry()

                if (hasMp4) {
                    // MP4 video is already H.264 compressed; stream with NO_COMPRESSION to keep memory O(1) and fast.
                    zipOut.setLevel(Deflater.NO_COMPRESSION)
                    zipOut.putNextEntry(ZipEntry(ARCORE_MP4_ENTRY))
                    BufferedInputStream(FileInputStream(arCoreMp4File), STREAM_BUFFER_BYTES).use { mp4In ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = mp4In.read(buffer)
                            if (read <= 0) break
                            zipOut.write(buffer, 0, read)
                        }
                    }
                    zipOut.closeEntry()
                }
            }

            CaptureBundleResult(
                zipFile = zipFile,
                fileName = fileName,
                fileSizeBytes = zipFile.length(),
                includesArCoreMp4 = hasMp4,
                summary = normalizedMetadata.telemetrySummary,
            )
        }

    fun formatMetadataJson(metadata: CaptureMetadata): String {
        val build = metadata.buildInfo
        val device = metadata.deviceInfo
        val summary = metadata.telemetrySummary
        return buildString {
            append("{\n")
            append("  \"appVersionName\": \"").append(escapeJson(build.appVersionName)).append("\",\n")
            append("  \"appVersionCode\": ").append(build.appVersionCode).append(",\n")
            append("  \"gitSha\": \"").append(escapeJson(build.gitSha)).append("\",\n")
            append("  \"buildTimeUtc\": \"").append(escapeJson(build.buildTimeUtc)).append("\",\n")
            append("  \"deviceManufacturer\": \"").append(escapeJson(device.deviceManufacturer)).append("\",\n")
            append("  \"deviceModel\": \"").append(escapeJson(device.deviceModel)).append("\",\n")
            append("  \"androidSdkInt\": ").append(device.androidSdkInt).append(",\n")
            append("  \"androidRelease\": \"").append(escapeJson(device.androidRelease)).append("\",\n")
            append("  \"arCoreVersion\": \"").append(escapeJson(device.arCoreVersion)).append("\",\n")
            append("  \"mode\": \"").append(escapeJson(metadata.mode)).append("\",\n")
            append("  \"opacity\": ").append(String.format(Locale.US, "%.3f", metadata.opacity.value)).append(",\n")
            append(
                "  \"yawNudgeDeg\": ",
            ).append(String.format(Locale.US, "%.2f", metadata.yawNudge.value)).append(",\n")
            append("  \"landmarkCount\": ").append(metadata.landmarkCount).append(",\n")
            append("  \"userNote\": \"").append(escapeJson(metadata.userNote)).append("\",\n")
            append("  \"includesArCoreMp4\": ").append(metadata.includesArCoreMp4).append(",\n")
            metadata.activeSceneId?.let { sceneId ->
                append("  \"activeSceneId\": \"").append(escapeJson(sceneId)).append("\",\n")
            }
            metadata.activeSceneName?.let { sceneName ->
                append("  \"activeSceneName\": \"").append(escapeJson(sceneName)).append("\",\n")
            }
            append("  \"placedObjectCount\": ").append(metadata.placedObjectCount).append(",\n")
            append("  \"telemetrySummary\": {\n")
            append("    \"frameCount\": ").append(summary.frameCount).append(",\n")
            append("    \"durationSeconds\": ")
                .append(String.format(Locale.US, "%.3f", summary.durationSeconds)).append(",\n")
            append("    \"averageFps\": ")
                .append(String.format(Locale.US, "%.2f", summary.averageFps)).append(",\n")
            append("    \"slerpBlendCount\": ").append(summary.slerpBlendCount).append(",\n")
            append("    \"pausedFrameCount\": ").append(summary.pausedFrameCount).append(",\n")
            append("    \"maxSingleFrameYawDeltaDeg\": ")
                .append(String.format(Locale.US, "%.3f", summary.maxSingleFrameYawDelta.value)).append("\n")
            append("  }\n")
            append("}\n")
        }
    }

    private fun currentUtcStamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())

    private fun escapeJson(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
}
