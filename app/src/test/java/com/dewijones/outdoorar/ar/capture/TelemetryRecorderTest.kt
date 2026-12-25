package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    ): CaptureFrameSample =
        CaptureFrameSample(
            elapsedSeconds = Seconds.clamped(elapsedSec, min = 0.0001f, max = 3600f),
            timestampNanos = (elapsedSec * 1_000_000_000.0).toLong(),
            sessionModeName = "arcore_live",
            trackingLabel = "TRACKING",
            yaw = Degrees(yawDeg),
            pitch = Degrees(5f),
            frameDeltaMs = 33.33f,
        )
}
