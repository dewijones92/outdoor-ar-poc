package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import com.dewijones.outdoorar.ar.text.FixedDecimal
import com.dewijones.outdoorar.ar.text.JsonText

data class CaptureTextFile(
    val name: String,
    val text: String,
)

object DiagnosticsBundle {
    const val SCENE_FACTS = "scene"
    const val SCENE_ID_FACT = "id"
    const val SCENE_OBJECTS_FACT = "objects"
    const val MOTION_CSV_HEADER =
        "event_ms,arrival_ms,source,alpha_deg,beta_deg,gamma_deg,qx,qy,qz,qw," +
            "compass_heading_deg,compass_accuracy_deg,screen_angle_deg"

    fun metadataFile(
        snapshot: DiagnosticsSnapshot,
        build: CaptureBuildInfo,
        browser: CaptureBrowserInfo,
        userNote: String,
    ): CaptureTextFile {
        val scene = browser.factsByGroup[SCENE_FACTS].orEmpty()
        val metadata =
            CaptureMetadata(
                buildInfo = build,
                deviceInfo = browser,
                mode = modeOf(snapshot.frames),
                opacity = Opacity.OPAQUE,
                yawNudge = snapshot.frames.lastOrNull()?.yawNudge ?: Degrees.ZERO,
                landmarkCount = 0,
                telemetrySummary = CaptureTelemetry.computeSummary(snapshot.samples),
                userNote = userNote,
                activeSceneId = scene[SCENE_ID_FACT]?.takeIf { it.isNotEmpty() },
                placedObjectCount = scene[SCENE_OBJECTS_FACT]?.toIntOrNull() ?: 0,
            )
        return CaptureTextFile(CaptureBundleFormat.METADATA_ENTRY, CaptureBundleFormat.metadataJson(metadata))
    }

    fun dataFiles(
        snapshot: DiagnosticsSnapshot,
        build: CaptureBuildInfo,
    ): List<CaptureTextFile> {
        val samples = snapshot.samples
        val trace = CaptureTelemetry.toSensorTraceDocument(samples, CaptureBundleFormat.traceDescription(build))
        return listOf(
            CaptureTextFile(CaptureBundleFormat.TELEMETRY_CSV_ENTRY, lines(CaptureTelemetry.csvLines(samples))),
            CaptureTextFile(CaptureBundleFormat.SENSOR_TRACE_ENTRY, SensorTraceCodec.toJson(trace)),
            CaptureTextFile(CaptureBundleFormat.MOTION_CSV_ENTRY, motionCsv(snapshot.readings)),
            CaptureTextFile(CaptureBundleFormat.EVENTS_ENTRY, lines(snapshot.events.asSequence().map(::eventLine))),
        )
    }

    private fun modeOf(frames: List<DiagnosticsFrame>): String {
        val walked = frames.count { it.walk != null }
        return when {
            walked == 0 -> DiagnosticsFrame.MODE
            walked == frames.size -> DiagnosticsFrame.MODE_WALK_AROUND
            else -> DiagnosticsFrame.MODE_BOTH
        }
    }

    private fun motionCsv(readings: List<MotionReading>): String =
        lines(sequenceOf(MOTION_CSV_HEADER) + readings.asSequence().map(::motionLine))

    private fun lines(lines: Sequence<String>): String =
        buildString {
            lines.forEach { append(it).append('\n') }
        }

    private fun motionLine(reading: MotionReading): String {
        val times = listOf(fixed(reading.eventMs, 1), fixed(reading.arrivalMs, 1))
        val values =
            when (reading) {
                is MotionReading.Euler ->
                    listOf(
                        if (reading.isCompassReferenced) "deviceorientation_absolute" else "deviceorientation",
                        degrees(reading.alpha),
                        degrees(reading.beta),
                        degrees(reading.gamma),
                        "",
                        "",
                        "",
                        "",
                        degrees(reading.compassHeading),
                        degrees(reading.compassAccuracy),
                    )
                is MotionReading.Quaternion ->
                    listOf(
                        "relative_orientation_sensor",
                        "",
                        "",
                        "",
                        FixedDecimal.format(reading.rotation.x, 6),
                        FixedDecimal.format(reading.rotation.y, 6),
                        FixedDecimal.format(reading.rotation.z, 6),
                        FixedDecimal.format(reading.rotation.w, 6),
                        "",
                        "",
                    )
            }
        return (times + values + reading.screenAngle.toString()).joinToString(",")
    }

    private fun eventLine(event: DiagnosticsEvent): String =
        "{\"tMs\": ${fixed(event.atMs, 1)}, \"kind\": ${JsonText.quoted(event.kind)}, " +
            "\"detail\": ${JsonText.quoted(event.detail)}}"

    private fun degrees(value: PreciseDegrees?): String = value?.let { fixed(it.value, 3) }.orEmpty()

    private fun fixed(
        value: Double,
        decimals: Int,
    ): String = FixedDecimal.format(value, decimals)
}
