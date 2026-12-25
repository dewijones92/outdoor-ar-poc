package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaptureTelemetryTest {
    @Test
    fun theSummaryHandlesAYawThatWrapsAndCountsBlendsAndPauses() {
        val samples =
            listOf(
                sampleAt(0.0001f, yawDeg = 179f, tracking = "TRACKING", blended = false),
                sampleAt(0.05f, yawDeg = -179f, tracking = "TRACKING", blended = true),
                sampleAt(0.10f, yawDeg = -173f, tracking = "PAUSED", blended = false),
            )

        val summary = CaptureTelemetry.computeSummary(samples)

        assertEquals(3, summary.frameCount)
        assertEquals(0.10f, summary.durationSeconds, 1e-3f)
        assertEquals(20f, summary.averageFps, 1e-1f)
        assertEquals(1, summary.slerpBlendCount)
        assertEquals(1, summary.pausedFrameCount)
        assertEquals(6f, summary.maxSingleFrameYawDelta.value, 1e-2f)
    }

    @Test
    fun theCsvAndTheTraceKeepEverySample() {
        val orientation = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(35f), Degrees(12f))
        val samples =
            listOf(
                sampleAt(0.10f, yawDeg = 35f, tracking = "TRACKING", blended = false).copy(
                    rawImuOrientation = orientation,
                    arCoreOrientation = orientation,
                    displayRotation = DisplayRotation.ROTATION_90,
                    yawNudge = Degrees(4.5f),
                ),
                sampleAt(0.15f, yawDeg = 37f, tracking = "PAUSED", blended = true).copy(
                    rawImuOrientation = orientation,
                    arCoreOrientation = orientation,
                ),
            )

        val csvLines = CaptureTelemetry.csvLines(samples).toList()
        assertEquals(3, csvLines.size)
        assertEquals(CaptureTelemetry.CSV_HEADER, csvLines.first())
        assertEquals("0,0.1000,arcore_live,TRACKING,35.000,5.000,0.000,false,33.25", csvLines[1])
        assertTrue(csvLines[2].contains("PAUSED"))

        val trace = CaptureTelemetry.toSensorTraceDocument(samples, "Garden test")
        assertEquals(2, trace.frames.size)
        assertEquals(0f, trace.frames.first().timeSec, 1e-4f)
        assertEquals(0.05f, trace.frames.last().timeSec, 1e-4f)
        assertEquals(DisplayRotation.ROTATION_90, trace.frames.first().displayRotation)
        assertEquals(4.5f, trace.frames.first().yawNudge.value, 1e-3f)
        assertEquals(2, SensorTraceCodec.parseJson(SensorTraceCodec.toJson(trace)).frames.size)
    }

    @Test
    fun theAndroidMetadataKeepsItsFieldsAndEscapesText() {
        val json =
            CaptureBundleFormat.metadataJson(
                CaptureMetadata(
                    buildInfo = CaptureBuildInfo("0.1.0", 1, "f3451ad", "2026-12-15T15:00:00Z"),
                    deviceInfo = CaptureDeviceInfo("Google", "Pixel 7", 35, "15", "1.46.0"),
                    mode = "arcore_hybrid",
                    opacity = Opacity.DEFAULT,
                    yawNudge = Degrees(3.5f),
                    landmarkCount = 6,
                    telemetrySummary = TelemetrySummary(frameCount = 2),
                    userNote = "A \"quoted\"\nnote",
                ),
            )

        assertTrue(json.contains("  \"deviceModel\": \"Pixel 7\",\n  \"androidSdkInt\": 35,\n"), json)
        assertTrue(json.contains("  \"opacity\": 0.850,\n  \"yawNudgeDeg\": 3.50,\n"), json)
        assertTrue(json.contains("\"userNote\": \"A \\\"quoted\\\"\\nnote\""), json)
        assertFalse(json.contains("platform"), json)
        assertTrue(json.endsWith("  }\n}\n"), json)
    }

    @Test
    fun theFileNameKeepsOnlySafeCharactersOfTheCommit() {
        assertEquals("capture_20261225_101112_abc12.zip", CaptureBundleFormat.fileName("20261225_101112", "abc/12"))
        assertEquals("capture_20261225_101112_unknown.zip", CaptureBundleFormat.fileName("20261225_101112", "--"))
    }

    private fun sampleAt(
        elapsedSec: Float,
        yawDeg: Float,
        tracking: String,
        blended: Boolean,
    ): CaptureFrameSample =
        CaptureFrameSample(
            elapsedSeconds = Seconds.clamped(elapsedSec, min = 0.0001f, max = 3600f),
            timestampNanos = (elapsedSec * 1_000_000_000.0).toLong(),
            sessionModeName = "arcore_live",
            trackingLabel = tracking,
            yaw = Degrees(yawDeg),
            pitch = Degrees(5f),
            wasSlerpBlended = blended,
            frameDeltaMs = 33.25f,
        )
}
