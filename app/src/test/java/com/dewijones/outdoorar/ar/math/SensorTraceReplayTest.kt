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
        val document = loadTraceDocument()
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

    private fun replayGardenTrace(frames: List<SensorTraceFrame>): ReplayMetrics {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstant = Seconds.require(0.12f),
                jumpBlendThreshold = Degrees(1.5f),
            )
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

    private fun loadTraceDocument(): SensorTraceDocument {
        val stream = javaClass.classLoader?.getResourceAsStream(FIXTURE_PATH)
        assertNotNull("Missing regression trace fixture $FIXTURE_PATH", stream)
        val jsonText = stream!!.bufferedReader().use { it.readText() }
        return SensorTraceCodec.parseJson(jsonText)
    }

    companion object {
        private const val FIXTURE_PATH = "traces/garden_walk_regression_trace.json"
    }
}
