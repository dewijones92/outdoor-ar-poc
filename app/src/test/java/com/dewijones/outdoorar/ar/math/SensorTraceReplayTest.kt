package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class SensorTraceReplayTest {
    private data class TraceFrame(
        val frame: Int,
        val timeSec: Float,
        val phase: String,
        val trackingState: String,
        val imuYawDeg: Float,
        val imuPitchDeg: Float,
        val arYawDeg: Float,
        val arPitchDeg: Float,
        val posX: Float,
        val posY: Float,
        val posZ: Float,
    )

    private data class ReplayMetrics(
        val maxBriskSweepErrorDeg: Float,
        val snapFrameDeltaDeg: Float,
        val convergenceFrameErrorDeg: Float,
        val convergencePosErrorMeters: Float,
        val maxPausedStepDeg: Float,
        val recoveryFirstStepDeg: Float,
        val finalErrorDeg: Float,
    )

    @Test
    fun gardenWalkRegressionTraceEnforcesAntiJumpAndZeroPanLagInvariants() {
        val frames = loadTraceFixture()
        assertEquals(120, frames.size)

        val metrics = replayGardenTrace(frames)

        assertTrue(
            "Expected zero brisk-sweep lag, got ${metrics.maxBriskSweepErrorDeg} deg",
            metrics.maxBriskSweepErrorDeg < 0.05f,
        )
        assertTrue(
            "Single-frame jump on 12 deg loop-closure snap must stay capped (< 4.5 deg), " +
                "got ${metrics.snapFrameDeltaDeg}",
            metrics.snapFrameDeltaDeg in 1.0f..4.5f,
        )
        assertTrue(
            "Snap must converge within 0.6s (< 0.5 deg), got ${metrics.convergenceFrameErrorDeg} deg",
            metrics.convergenceFrameErrorDeg < 0.5f,
        )
        assertTrue(
            "Position snap must converge within 0.6s (< 0.08 m deadband during walk), " +
                "got ${metrics.convergencePosErrorMeters} m",
            metrics.convergencePosErrorMeters < 0.08f,
        )
        assertTrue(
            "PAUSED sky-tilt IMU carry-through must stay smooth (< 3.5 deg/frame), got ${metrics.maxPausedStepDeg}",
            metrics.maxPausedStepDeg < 3.5f,
        )
        assertTrue(
            "Recovery from PAUSED must not teleport (< 3.5 deg), got ${metrics.recoveryFirstStepDeg}",
            metrics.recoveryFirstStepDeg < 3.5f,
        )
        assertTrue(
            "Final recovered orientation must converge (< 0.5 deg), got ${metrics.finalErrorDeg}",
            metrics.finalErrorDeg < 0.5f,
        )
        assertTrue("Trace must cover >= 100 deg total sweep", abs(frames.last().arYawDeg) > 100f)
    }

    private fun replayGardenTrace(frames: List<TraceFrame>): ReplayMetrics {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstantSeconds = 0.12f,
                jumpBlendThresholdDegrees = 1.5f,
            )
        var previousTime = 0f
        var previousOrientation: Quaternion? = null
        var frozenPausedPosition: Vec3? = null
        var maxBriskSweepErrorDeg = 0f
        var snapFrameDeltaDeg = 0f
        var maxPausedStepDeg = 0f
        var recoveryFirstStepDeg = 0f
        var convergenceFrameErrorDeg = Float.MAX_VALUE
        var convergencePosErrorMeters = Float.MAX_VALUE

        for (sample in frames) {
            val dt = if (sample.frame == 0) 1f / 30f else (sample.timeSec - previousTime).coerceAtLeast(1e-3f)
            previousTime = sample.timeSec

            val imuQuat = yawPitchToWorldQuaternion(sample.imuYawDeg, sample.imuPitchDeg)
            val arQuat = yawPitchToWorldQuaternion(sample.arYawDeg, sample.arPitchDeg)
            val arPos = Vec3(sample.posX, sample.posY, sample.posZ)

            val filtered = stepFilter(filter, sample.trackingState, arPos, arQuat, imuQuat, dt)
            val stepAngle =
                previousOrientation?.let { prev ->
                    RotationMath.angularDistanceDegrees(prev, filtered.orientation)
                } ?: 0f
            previousOrientation = filtered.orientation

            when (sample.phase) {
                "brisk_sweep" -> {
                    assertFalse("Brisk sweep must not lag at frame ${sample.frame}", filtered.wasSlerpBlended)
                    val sweepErr = RotationMath.angularDistanceDegrees(filtered.orientation, arQuat)
                    maxBriskSweepErrorDeg = maxOf(maxBriskSweepErrorDeg, sweepErr)
                }
                "loop_closure_snap" -> {
                    assertTrue("12 deg loop-closure snap must blend", filtered.wasSlerpBlended)
                    snapFrameDeltaDeg = stepAngle
                }
                "snap_convergence" ->
                    if (sample.frame == 78) {
                        convergenceFrameErrorDeg = RotationMath.angularDistanceDegrees(filtered.orientation, arQuat)
                        convergencePosErrorMeters = filtered.position.distanceTo(arPos)
                    }
                "paused_sky_tilt" -> {
                    assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, filtered.source)
                    val anchorPos = frozenPausedPosition ?: filtered.position.also { frozenPausedPosition = it }
                    assertEquals(0f, filtered.position.distanceTo(anchorPos), 1e-5f)
                    maxPausedStepDeg = maxOf(maxPausedStepDeg, stepAngle)
                }
                "paused_recovery" ->
                    if (sample.frame == 95) {
                        recoveryFirstStepDeg = stepAngle
                    }
            }
        }

        val finalTarget = yawPitchToWorldQuaternion(frames.last().arYawDeg, frames.last().arPitchDeg)
        val finalError = RotationMath.angularDistanceDegrees(requireNotNull(previousOrientation), finalTarget)
        return ReplayMetrics(
            maxBriskSweepErrorDeg = maxBriskSweepErrorDeg,
            snapFrameDeltaDeg = snapFrameDeltaDeg,
            convergenceFrameErrorDeg = convergenceFrameErrorDeg,
            convergencePosErrorMeters = convergencePosErrorMeters,
            maxPausedStepDeg = maxPausedStepDeg,
            recoveryFirstStepDeg = recoveryFirstStepDeg,
            finalErrorDeg = finalError,
        )
    }

    private fun stepFilter(
        filter: AntiJumpPoseFilter,
        trackingState: String,
        arPos: Vec3,
        arQuat: Quaternion,
        imuQuat: Quaternion,
        dt: Float,
    ): FilteredPose =
        if (trackingState == "TRACKING") {
            filter.updateArCoreTracking(
                arCorePosition = arPos,
                arCoreWorldFromCamera = arQuat,
                imuWorldFromCamera = imuQuat,
                deltaTimeSeconds = dt,
            )
        } else {
            filter.updateArCorePausedWithImuFallback(imuWorldFromCamera = imuQuat)
        }

    private fun yawPitchToWorldQuaternion(
        yawDeg: Float,
        pitchDeg: Float,
    ): Quaternion {
        val yawQuat = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-yawDeg * PI / 180.0).toFloat())
        val pitchQuat = Quaternion.fromAxisAngle(Vec3.UNIT_X, (pitchDeg * PI / 180.0).toFloat())
        return (yawQuat * pitchQuat).normalized()
    }

    private fun loadTraceFixture(): List<TraceFrame> {
        val stream = javaClass.classLoader?.getResourceAsStream(FIXTURE_PATH)
        assertNotNull("Missing regression trace fixture $FIXTURE_PATH", stream)
        val jsonText = stream!!.bufferedReader().use { it.readText() }

        val objectRegex = Regex("\\{[^{}]*\"frame\"\\s*:[^{}]*\\}")
        return objectRegex.findAll(jsonText).map { match ->
            val block = match.value
            TraceFrame(
                frame = extractNumber(block, "frame").toInt(),
                timeSec = extractNumber(block, "timeSec"),
                phase = extractString(block, "phase"),
                trackingState = extractString(block, "trackingState"),
                imuYawDeg = extractNumber(block, "imuYawDeg"),
                imuPitchDeg = extractNumber(block, "imuPitchDeg"),
                arYawDeg = extractNumber(block, "arYawDeg"),
                arPitchDeg = extractNumber(block, "arPitchDeg"),
                posX = extractNumber(block, "posX"),
                posY = extractNumber(block, "posY"),
                posZ = extractNumber(block, "posZ"),
            )
        }.toList()
    }

    private fun extractNumber(
        jsonBlock: String,
        key: String,
    ): Float {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
        val match = regex.find(jsonBlock) ?: error("Missing numeric field $key")
        return match.groupValues[1].toFloat()
    }

    private fun extractString(
        jsonBlock: String,
        key: String,
    ): String {
        val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"")
        val match = regex.find(jsonBlock) ?: error("Missing string field $key")
        return match.groupValues[1]
    }

    companion object {
        private const val FIXTURE_PATH = "traces/garden_walk_regression_trace.json"
    }
}
