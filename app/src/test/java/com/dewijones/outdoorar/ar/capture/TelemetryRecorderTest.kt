package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TelemetryRecorderTest {
    @Test
    fun recordsOnlyWhileActiveAndEvictsOldestBeyondCapacity() {
        val recorder = TelemetryRecorder(maxSamples = 3)
        recorder.record(sampleAt(0.1f, yawDeg = 10f))
        assertFalse(recorder.isRecording())
        assertEquals(0, recorder.stopAndSnapshot().samples.size)

        recorder.start()
        assertTrue(recorder.isRecording())
        recorder.record(sampleAt(0.1f, yawDeg = 10f))
        recorder.record(sampleAt(0.2f, yawDeg = 20f))
        recorder.record(sampleAt(0.3f, yawDeg = 30f))
        recorder.record(sampleAt(0.4f, yawDeg = 40f))

        val snapshot = recorder.stopAndSnapshot()
        assertFalse(recorder.isRecording())
        assertEquals(3, snapshot.samples.size)
        assertEquals(20f, snapshot.samples.first().yaw.value, 1e-3f)
        assertEquals(40f, snapshot.samples.last().yaw.value, 1e-3f)
    }

    @Test
    fun computeSummaryHandlesWrappedYawDeltaAndCounts() {
        val samples =
            listOf(
                sampleAt(0.00f, yawDeg = 179f, tracking = "TRACKING", blended = false),
                sampleAt(0.05f, yawDeg = -179f, tracking = "TRACKING", blended = true),
                sampleAt(0.10f, yawDeg = -173f, tracking = "PAUSED", blended = false),
            )

        val summary = TelemetryRecorder.computeSummary(samples)
        assertEquals(3, summary.frameCount)
        assertEquals(0.10f, summary.durationSeconds, 1e-3f)
        assertEquals(20f, summary.averageFps, 1e-1f)
        assertEquals(1, summary.slerpBlendCount)
        assertEquals(1, summary.pausedFrameCount)
        // Wrap from +179 to -179 is 2 deg, then -179 to -173 is 6 deg (must not spike to 358 deg).
        assertEquals(6f, summary.maxSingleFrameYawDelta.value, 1e-2f)
    }

    @Test
    fun writeCsvAndSensorTraceDocumentPreserveSamples() {
        val ori = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(35f), Degrees(12f))
        val samples =
            listOf(
                sampleAt(0.10f, yawDeg = 35f, tracking = "TRACKING", blended = false).copy(
                    rawImuOrientation = ori,
                    arCoreOrientation = ori,
                    displayRotation = DisplayRotation.ROTATION_90,
                    yawNudge = Degrees(4.5f),
                ),
                sampleAt(0.15f, yawDeg = 37f, tracking = "PAUSED", blended = true).copy(
                    rawImuOrientation = ori,
                    arCoreOrientation = ori,
                ),
            )

        val csvOut = ByteArrayOutputStream()
        TelemetryRecorder.writeCsv(samples, csvOut)
        val csvLines = csvOut.toString(Charsets.UTF_8.name()).trim().lines()
        assertEquals(3, csvLines.size)
        assertTrue(csvLines.first().startsWith("frame,elapsed_sec,mode,tracking"))
        assertTrue(csvLines[1].contains("TRACKING"))
        assertTrue(csvLines[2].contains("PAUSED"))

        val traceDoc = TelemetryRecorder.toSensorTraceDocument(samples, "Garden test")
        assertEquals(2, traceDoc.frames.size)
        assertEquals(0f, traceDoc.frames.first().timeSec, 1e-4f)
        assertEquals(0.05f, traceDoc.frames.last().timeSec, 1e-4f)
        assertEquals(DisplayRotation.ROTATION_90, traceDoc.frames.first().displayRotation)
        assertEquals(4.5f, traceDoc.frames.first().yawNudge.value, 1e-3f)
    }

    @Test
    fun skipsDuplicateConsecutiveTimestampsFromFasterGlRenderLoop() {
        val recorder = TelemetryRecorder()
        recorder.start()

        val firstFrame = sampleAt(0.033f, yawDeg = 10f).copy(timestampNanos = 1_000_000_000L)
        val duplicateTick = sampleAt(0.049f, yawDeg = 10.5f).copy(timestampNanos = 1_000_000_000L)
        val secondFrame = sampleAt(0.066f, yawDeg = 12f).copy(timestampNanos = 1_033_333_333L)
        val secondDuplicate = sampleAt(0.082f, yawDeg = 12.2f).copy(timestampNanos = 1_033_333_333L)

        recorder.record(firstFrame)
        recorder.record(duplicateTick)
        recorder.record(secondFrame)
        recorder.record(secondDuplicate)

        val snapshot = recorder.stopAndSnapshot()
        assertEquals(2, snapshot.samples.size)
        assertEquals(1_000_000_000L, snapshot.samples[0].timestampNanos)
        assertEquals(1_033_333_333L, snapshot.samples[1].timestampNanos)
        assertEquals(10f, snapshot.samples[0].yaw.value, 1e-3f)
        assertEquals(12f, snapshot.samples[1].yaw.value, 1e-3f)
    }

    private fun sampleAt(
        elapsedSec: Float,
        yawDeg: Float,
        tracking: String = "TRACKING",
        blended: Boolean = false,
    ): CaptureFrameSample =
        CaptureFrameSample(
            elapsedSeconds = Seconds.clamped(elapsedSec, min = 0.0001f, max = 3600f),
            timestampNanos = (elapsedSec * 1_000_000_000.0).toLong(),
            sessionModeName = "arcore_live",
            trackingLabel = tracking,
            yaw = Degrees(yawDeg),
            pitch = Degrees(5f),
            wasSlerpBlended = blended,
            frameDeltaMs = 33.33f,
        )
}
