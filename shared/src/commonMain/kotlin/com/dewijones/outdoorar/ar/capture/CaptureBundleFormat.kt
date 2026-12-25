package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.text.FixedDecimal
import com.dewijones.outdoorar.ar.text.JsonText

object CaptureBundleFormat {
    const val METADATA_ENTRY = "capture_metadata.json"
    const val TELEMETRY_CSV_ENTRY = "telemetry.csv"
    const val SENSOR_TRACE_ENTRY = "sensor_trace.json"
    const val ARCORE_MP4_ENTRY = "arcore_dataset.mp4"
    const val MOTION_CSV_ENTRY = "motion.csv"
    const val EVENTS_ENTRY = "events.jsonl"

    fun fileName(
        timestampUtc: String,
        gitSha: String,
    ): String = "capture_${timestampUtc}_${safeSha(gitSha)}.zip"

    fun traceDescription(build: CaptureBuildInfo): String =
        "Field capture ${build.appVersionName} (${safeSha(build.gitSha)})"

    fun metadataJson(metadata: CaptureMetadata): String {
        val build = metadata.buildInfo
        return buildString {
            append("{\n")
            appendField("appVersionName", JsonText.quoted(build.appVersionName))
            appendField("appVersionCode", build.appVersionCode.toString())
            appendField("gitSha", JsonText.quoted(build.gitSha))
            appendField("buildTimeUtc", JsonText.quoted(build.buildTimeUtc))
            when (val device = metadata.deviceInfo) {
                is CaptureDeviceInfo -> appendAndroid(device)
                is CaptureBrowserInfo -> appendBrowser(device)
            }
            appendField("mode", JsonText.quoted(metadata.mode))
            appendField("opacity", FixedDecimal.format(metadata.opacity.value, 3))
            appendField("yawNudgeDeg", FixedDecimal.format(metadata.yawNudge.value, 2))
            appendField("landmarkCount", metadata.landmarkCount.toString())
            appendField("userNote", JsonText.quoted(metadata.userNote))
            appendField("includesArCoreMp4", metadata.includesArCoreMp4.toString())
            metadata.activeSceneId?.let { appendField("activeSceneId", JsonText.quoted(it)) }
            metadata.activeSceneName?.let { appendField("activeSceneName", JsonText.quoted(it)) }
            appendField("placedObjectCount", metadata.placedObjectCount.toString())
            appendSummary(metadata.telemetrySummary)
            append("}\n")
        }
    }

    private fun safeSha(gitSha: String): String = gitSha.filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }

    private fun StringBuilder.appendField(
        name: String,
        json: String,
    ) {
        append("  \"").append(name).append("\": ").append(json).append(",\n")
    }

    private fun StringBuilder.appendAndroid(device: CaptureDeviceInfo) {
        appendField("deviceManufacturer", JsonText.quoted(device.deviceManufacturer))
        appendField("deviceModel", JsonText.quoted(device.deviceModel))
        appendField("androidSdkInt", device.androidSdkInt.toString())
        appendField("androidRelease", JsonText.quoted(device.androidRelease))
        appendField("arCoreVersion", JsonText.quoted(device.arCoreVersion))
    }

    private fun StringBuilder.appendBrowser(device: CaptureBrowserInfo) {
        appendField("platform", JsonText.quoted("web"))
        device.cameraVideoName?.let { appendField("cameraVideo", JsonText.quoted(it)) }
        device.factsByGroup.forEach { (group, facts) ->
            val body =
                facts.entries.joinToString(",\n") { (name, value) ->
                    "    ${JsonText.quoted(name)}: ${JsonText.quoted(value)}"
                }
            appendField(JsonText.escape(group), "{\n$body\n  }")
        }
    }

    private fun StringBuilder.appendSummary(summary: TelemetrySummary) {
        append("  \"telemetrySummary\": {\n")
        append("    \"frameCount\": ").append(summary.frameCount).append(",\n")
        append("    \"durationSeconds\": ").append(FixedDecimal.format(summary.durationSeconds, 3)).append(",\n")
        append("    \"averageFps\": ").append(FixedDecimal.format(summary.averageFps, 2)).append(",\n")
        append("    \"slerpBlendCount\": ").append(summary.slerpBlendCount).append(",\n")
        append("    \"pausedFrameCount\": ").append(summary.pausedFrameCount).append(",\n")
        append("    \"maxSingleFrameYawDeltaDeg\": ")
            .append(FixedDecimal.format(summary.maxSingleFrameYawDelta.value, 3)).append("\n")
        append("  }\n")
    }
}
