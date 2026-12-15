package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SensorTraceReplayTest {
    private data class ReplayMetrics(
        val maxBriskSweepError: Degrees,
        val snapFrameDelta: Degrees,
        val convergenceFrameError: Degrees,
        val convergencePosError: Meters,
        val maxPausedStep: Degrees,
        val recoveryFirstStep: Degrees,
        val finalError: Degrees,
    )

    @Test
    fun gardenWalkRegressionTraceEnforcesAntiJumpAndZeroPanLagInvariants() {
        val document = loadTraceDocument(FIXTURE_PATH)
        val frames = document.frames
        assertEquals(120, frames.size)

        val metrics = replayGardenTrace(frames)

        assertTrue(
            "Expected zero brisk-sweep lag, got ${metrics.maxBriskSweepError.value} deg",
            metrics.maxBriskSweepError < Degrees(0.05f),
        )
        assertTrue(
            "Single-frame jump on 12 deg loop-closure snap must stay capped (< 4.5 deg), " +
                "got ${metrics.snapFrameDelta.value}",
            metrics.snapFrameDelta.value in 1.0f..4.5f,
        )
        assertTrue(
            "Snap must converge within 0.6s (< 0.5 deg), got ${metrics.convergenceFrameError.value} deg",
            metrics.convergenceFrameError < Degrees(0.5f),
        )
        assertTrue(
            "Position snap must converge within 0.6s (< 0.08 m deadband during walk), " +
                "got ${metrics.convergencePosError.value} m",
            metrics.convergencePosError < Meters(0.08f),
        )
        assertTrue(
            "PAUSED sky-tilt IMU carry-through must stay smooth (< 3.5 deg/frame), got ${metrics.maxPausedStep.value}",
            metrics.maxPausedStep < Degrees(3.5f),
        )
        assertTrue(
            "Recovery from PAUSED must not teleport (< 3.5 deg), got ${metrics.recoveryFirstStep.value}",
            metrics.recoveryFirstStep < Degrees(3.5f),
        )
        assertTrue(
            "Final recovered orientation must converge (< 0.5 deg), got ${metrics.finalError.value}",
            metrics.finalError < Degrees(0.5f),
        )
        assertTrue("Trace must cover >= 100 deg total sweep", abs(frames.last().arYaw.value) > 100f)
    }

    @Test
    fun realPixel7FieldCaptureTraceHasZeroFalseSlerpAndBoundedSteps() {
        val document = loadTraceDocument(REAL_PIXEL7_FIXTURE_PATH)
        val frames = document.frames
        assertTrue("Expected >= 450 real Pixel 7 frames, got ${frames.size}", frames.size >= 450)
        assertEquals("Relative fixture timestamps must start at 0", 0L, frames.first().timestampNs)

        val filter = AntiJumpPoseFilter()
        var previousOrientation: DisplayAlignedRotation? = null
        var previousTimestampNs = -1L
        var blendCount = 0
        var maxStep = Degrees.ZERO

        for (sample in frames) {
            assertTrue(
                "Deduplicated fixture must have strictly increasing timestamps at frame ${sample.frame}",
                sample.timestampNs > previousTimestampNs,
            )
            previousTimestampNs = sample.timestampNs

            val filtered = filter.step(sample.toTrackingInput())
            val q = filtered.orientation.quaternion
            val normSq = q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w
            assertTrue("Orientation quaternion must stay finite and unit length", normSq.isFinite())
            assertEquals(1.0f, normSq, 1e-3f)
            assertTrue(
                filtered.position.x.isFinite() && filtered.position.y.isFinite() && filtered.position.z.isFinite(),
            )

            if (filtered.wasSlerpBlended) blendCount++
            previousOrientation?.let { prev ->
                val step = prev.angularDistanceTo(filtered.orientation)
                if (step > maxStep) maxStep = step
            }
            previousOrientation = filtered.orientation
        }

        assertEquals(
            "Real Pixel 7 smooth outdoor motion must trigger zero false slerp blends",
            0,
            blendCount,
        )
        assertTrue(
            "Max single-frame angular step on real Pixel 7 turn must stay bounded (< 8.0 deg), got ${maxStep.value}",
            maxStep < Degrees(8.0f),
        )
    }

    private fun replayGardenTrace(frames: List<SensorTraceFrame>): ReplayMetrics {
        val filter = AntiJumpPoseFilter()
        var previousOrientation: DisplayAlignedRotation? = null
        var frozenPausedPosition: Vec3? = null
        var maxBriskSweepError = Degrees.ZERO
        var snapFrameDelta = Degrees.ZERO
        var maxPausedStep = Degrees.ZERO
        var recoveryFirstStep = Degrees.ZERO
        var convergenceFrameError = Degrees(Float.MAX_VALUE)
        var convergencePosError = Meters(Float.MAX_VALUE)

        for (sample in frames) {
            val arPos = Vec3(sample.posX, sample.posY, sample.posZ)
            val filtered = filter.step(sample.toTrackingInput())
            val stepAngle = previousOrientation?.angularDistanceTo(filtered.orientation) ?: Degrees.ZERO
            previousOrientation = filtered.orientation

            when (sample.phase) {
                "brisk_sweep" -> {
                    assertFalse("Brisk sweep must not lag at frame ${sample.frame}", filtered.wasSlerpBlended)
                    val sweepErr = filtered.orientation.angularDistanceTo(sample.arCoreOrientation)
                    if (sweepErr > maxBriskSweepError) maxBriskSweepError = sweepErr
                }
                "loop_closure_snap" -> {
                    assertTrue("12 deg loop-closure snap must blend", filtered.wasSlerpBlended)
                    snapFrameDelta = stepAngle
                }
                "snap_convergence" ->
                    if (sample.frame == 78) {
                        convergenceFrameError = filtered.orientation.angularDistanceTo(sample.arCoreOrientation)
                        convergencePosError = filtered.position.distanceMetersTo(arPos)
                    }
                "paused_sky_tilt" -> {
                    assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, filtered.source)
                    val anchorPos = frozenPausedPosition ?: filtered.position.also { frozenPausedPosition = it }
                    assertEquals(0f, filtered.position.distanceTo(anchorPos), 1e-5f)
                    if (stepAngle > maxPausedStep) maxPausedStep = stepAngle
                }
                "paused_recovery" ->
                    if (sample.frame == 95) {
                        recoveryFirstStep = stepAngle
                    }
            }
        }

        val finalTarget = frames.last().arCoreOrientation
        val finalError = requireNotNull(previousOrientation).angularDistanceTo(finalTarget)
        return ReplayMetrics(
            maxBriskSweepError = maxBriskSweepError,
            snapFrameDelta = snapFrameDelta,
            convergenceFrameError = convergenceFrameError,
            convergencePosError = convergencePosError,
            maxPausedStep = maxPausedStep,
            recoveryFirstStep = recoveryFirstStep,
            finalError = finalError,
        )
    }

    private fun loadTraceDocument(path: String): SensorTraceDocument {
        val stream = javaClass.classLoader?.getResourceAsStream(path)
        assertNotNull("Missing regression trace fixture $path", stream)
        val jsonText = stream!!.bufferedReader().use { it.readText() }
        return SensorTraceCodec.parseJson(jsonText)
    }

    companion object {
        private const val FIXTURE_PATH = "traces/garden_walk_regression_trace.json"
        private const val REAL_PIXEL7_FIXTURE_PATH = "traces/pixel7_real_field_capture_trace.json"
    }
}
