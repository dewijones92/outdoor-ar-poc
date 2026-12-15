package com.dewijones.outdoorar.ar.capture

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface UploadOutcome {
    data class Success(
        val releaseUrl: String,
        val assetName: String,
    ) : UploadOutcome

    data object MissingToken : UploadOutcome

    data class InvalidRepo(val repoSlug: String) : UploadOutcome

    data class HttpFailure(
        val statusCode: Int,
        val message: String,
    ) : UploadOutcome

    data class NetworkFailure(val message: String) : UploadOutcome
}

object GitHubCaptureUploader {
    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 120_000
    private const val STREAM_BUFFER_BYTES = 64 * 1024

    fun isValidRepoSlug(repoSlug: String): Boolean = REPO_SLUG_REGEX.matches(repoSlug.trim())

    fun buildReleaseTag(
        gitSha: String,
        timestampUtc: String = currentUtcTagStamp(),
    ): String {
        val cleanSha = gitSha.filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }
        return "capture-$timestampUtc-$cleanSha"
    }

    fun stripUploadUrlTemplate(rawUploadUrl: String): String = rawUploadUrl.substringBefore("{")

    fun buildAssetUploadUrl(
        rawUploadUrl: String,
        assetFileName: String,
    ): String {
        val base = stripUploadUrlTemplate(rawUploadUrl)
        val encoded = URLEncoder.encode(assetFileName, "UTF-8")
        return "$base?name=$encoded"
    }

    fun buildReleaseRequestJson(
        tagName: String,
        metadata: CaptureMetadata,
    ): String {
        val build = metadata.buildInfo
        val device = metadata.deviceInfo
        val summary = metadata.telemetrySummary
        val bodyText =
            buildString {
                append("Field capture uploaded from Outdoor AR PoC.\n\n")
                append("- App version: v").append(build.appVersionName)
                    .append(" (").append(build.gitSha).append(")\n")
                append("- Device: ").append(device.deviceManufacturer).append(' ')
                    .append(device.deviceModel).append(" (Android ").append(device.androidRelease)
                    .append(", API ").append(device.androidSdkInt).append(")\n")
                append("- Mode: ").append(metadata.mode).append('\n')
                append("- Includes ARCore MP4: ").append(metadata.includesArCoreMp4).append('\n')
                append("- Frames: ").append(summary.frameCount)
                    .append(
                        String.format(
                            Locale.US,
                            " (%.1fs, %.1f fps)\n",
                            summary.durationSeconds,
                            summary.averageFps,
                        ),
                    )
                append("- Slerp blends: ").append(summary.slerpBlendCount)
                    .append(" | Paused frames: ").append(summary.pausedFrameCount).append('\n')
                if (metadata.userNote.isNotBlank()) {
                    append("- Note: ").append(metadata.userNote).append('\n')
                }
            }
        return buildString {
            append('{')
            append("\"tag_name\":\"").append(escapeJson(tagName)).append("\",")
            append("\"name\":\"").append(escapeJson("Field Capture $tagName")).append("\",")
            append("\"body\":\"").append(escapeJson(bodyText)).append("\",")
            append("\"draft\":false,")
            append("\"prerelease\":false")
            append('}')
        }
    }

    suspend fun uploadBundle(
        repoSlug: String,
        pat: String?,
        zipFile: File,
        metadata: CaptureMetadata,
        apiBaseUrl: String = "https://api.github.com",
    ): UploadOutcome =
        withContext(Dispatchers.IO) {
            val trimmedPat = pat?.trim().orEmpty()
            if (trimmedPat.isEmpty()) return@withContext UploadOutcome.MissingToken

            val cleanedRepo = repoSlug.trim()
            if (!isValidRepoSlug(cleanedRepo)) return@withContext UploadOutcome.InvalidRepo(cleanedRepo)
            if (!zipFile.isFile) return@withContext UploadOutcome.NetworkFailure("Bundle file not found")

            try {
                val tag = buildReleaseTag(metadata.buildInfo.gitSha)
                val releasePayload = buildReleaseRequestJson(tag, metadata)
                val createResponse =
                    postJson(
                        url = "$apiBaseUrl/repos/$cleanedRepo/releases",
                        pat = trimmedPat,
                        jsonBody = releasePayload,
                    )
                if (createResponse.code !in 200..299) {
                    return@withContext UploadOutcome.HttpFailure(
                        statusCode = createResponse.code,
                        message = "Create release failed (HTTP ${createResponse.code})",
                    )
                }

                val rawUploadUrl =
                    extractJsonString(createResponse.body, "upload_url")
                        ?: return@withContext UploadOutcome.HttpFailure(
                            statusCode = createResponse.code,
                            message = "Release response missing upload_url",
                        )
                val htmlUrl =
                    extractJsonString(createResponse.body, "html_url")
                        ?: "https://github.com/$cleanedRepo/releases"

                val uploadEndpoint = buildAssetUploadUrl(rawUploadUrl, zipFile.name)
                val uploadResponse = streamZipAsset(uploadEndpoint, trimmedPat, zipFile)
                if (uploadResponse.code !in 200..299) {
                    return@withContext UploadOutcome.HttpFailure(
                        statusCode = uploadResponse.code,
                        message = "Upload asset failed (HTTP ${uploadResponse.code})",
                    )
                }

                UploadOutcome.Success(releaseUrl = htmlUrl, assetName = zipFile.name)
            } catch (exc: IOException) {
                UploadOutcome.NetworkFailure(exc.message ?: "Network error while uploading capture")
            }
        }

    private data class HttpResult(
        val code: Int,
        val body: String,
    )

    private fun postJson(
        url: String,
        pat: String,
        jsonBody: String,
    ): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("Authorization", "Bearer $pat")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")

            val bytes = jsonBody.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResult(code = code, body = body)
        } finally {
            conn.disconnect()
        }
    }

    private fun streamZipAsset(
        url: String,
        pat: String,
        zipFile: File,
    ): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("Authorization", "Bearer $pat")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("Content-Type", "application/zip")
            // Fixed-length streaming avoids buffering multi-megabyte MP4 zips in JVM heap.
            conn.setFixedLengthStreamingMode(zipFile.length())

            conn.outputStream.use { out ->
                copyFileToStream(zipFile, out)
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResult(code = code, body = body)
        } finally {
            conn.disconnect()
        }
    }

    private fun copyFileToStream(
        file: File,
        out: OutputStream,
    ) {
        BufferedInputStream(FileInputStream(file), STREAM_BUFFER_BYTES).use { input ->
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
            out.flush()
        }
    }

    private fun extractJsonString(
        json: String,
        key: String,
    ): String? {
        val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"")
        return regex.find(json)?.groupValues?.get(1)?.replace("\\/", "/")
    }

    private fun currentUtcTagStamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())

    private fun escapeJson(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
}
