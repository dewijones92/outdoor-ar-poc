package com.dewijones.outdoorar.ar.capture

import android.content.Context
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object CaptureBundlePacker {
    const val CAPTURES_DIR_NAME = "field_captures"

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
            val fileName = CaptureBundleFormat.fileName(timestampUtc, metadata.buildInfo.gitSha)
            val zipFile = File(outputDir, fileName)
            val normalizedMetadata = metadata.copy(includesArCoreMp4 = hasMp4)
            val traceDoc =
                CaptureTelemetry.toSensorTraceDocument(
                    samples = samples,
                    description = CaptureBundleFormat.traceDescription(normalizedMetadata.buildInfo),
                )

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile), STREAM_BUFFER_BYTES)).use { zipOut ->
                zipOut.setLevel(Deflater.BEST_SPEED)

                zipOut.putNextEntry(ZipEntry(CaptureBundleFormat.METADATA_ENTRY))
                zipOut.write(CaptureBundleFormat.metadataJson(normalizedMetadata).toByteArray(Charsets.UTF_8))
                zipOut.closeEntry()

                zipOut.putNextEntry(ZipEntry(CaptureBundleFormat.TELEMETRY_CSV_ENTRY))
                writeCsv(samples, zipOut)
                zipOut.closeEntry()

                zipOut.putNextEntry(ZipEntry(CaptureBundleFormat.SENSOR_TRACE_ENTRY))
                zipOut.write(SensorTraceCodec.toJson(traceDoc).toByteArray(Charsets.UTF_8))
                zipOut.closeEntry()

                if (hasMp4) {
                    // MP4 video is already H.264 compressed; stream with NO_COMPRESSION to keep memory O(1) and fast.
                    zipOut.setLevel(Deflater.NO_COMPRESSION)
                    zipOut.putNextEntry(ZipEntry(CaptureBundleFormat.ARCORE_MP4_ENTRY))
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

    private fun writeCsv(
        samples: List<CaptureFrameSample>,
        outputStream: OutputStream,
    ) {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8))
        CaptureTelemetry.csvLines(samples).forEach { line ->
            writer.write(line)
            writer.newLine()
        }
        writer.flush()
    }

    private fun currentUtcStamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
}
