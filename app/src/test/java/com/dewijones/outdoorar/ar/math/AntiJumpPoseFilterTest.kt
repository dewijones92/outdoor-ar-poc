package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class AntiJumpPoseFilterTest {
    @Test
    fun gyro3DofModeAppliesYawNudgeAndKeepsOriginPosition() {
        val filter = AntiJumpPoseFilter()
        val rawImu = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-10.0 * PI / 180.0).toFloat())

        val pose = filter.updateGyro3Dof(rawImu, yawNudgeDegrees = 25f)

        assertEquals(TrackingSource.GYRO_3DOF, pose.source)
        assertEquals(Vec3.ZERO, pose.position)
        assertFalse(pose.wasSlerpBlended)
        val yawPitch = RotationMath.extractYawPitchDegrees(pose.orientation)
        assertEquals(35f, yawPitch.yawDegrees, 1e-2f)
    }

    @Test
    fun arCoreLoopClosureJumpIsSlerpBlendedInsteadOfSingleFrameSnap() {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstantSeconds = 0.12f,
                jumpBlendThresholdDegrees = 1.5f,
            )
        val initialOri = Quaternion.IDENTITY
        val firstPose =
            filter.updateArCoreTracking(
                arCorePosition = Vec3(0f, 1.5f, 0f),
                arCoreWorldFromCamera = initialOri,
                imuWorldFromCamera = initialOri,
                deltaTimeSeconds = 1f / 30f,
            )
        assertFalse(firstPose.wasSlerpBlended)

        val jumpedTargetOri = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-24.0 * PI / 180.0).toFloat())
        val jumpedTargetPos = Vec3(0.35f, 1.5f, 0f)

        val blended =
            filter.updateArCoreTracking(
                arCorePosition = jumpedTargetPos,
                arCoreWorldFromCamera = jumpedTargetOri,
                imuWorldFromCamera = initialOri,
                deltaTimeSeconds = 1f / 30f,
            )

        assertEquals(TrackingSource.ARCORE_TRACKING, blended.source)
        assertTrue(blended.wasSlerpBlended)
        val yawAfterOneFrame = RotationMath.extractYawPitchDegrees(blended.orientation).yawDegrees
        assertTrue("Expected partial blend, got $yawAfterOneFrame", yawAfterOneFrame > 2f && yawAfterOneFrame < 12f)
        assertTrue(blended.position.x > 0.03f && blended.position.x < 0.2f)

        // Repeated updates converge cleanly to the relocalized target pose.
        var latest = blended
        repeat(40) {
            latest =
                filter.updateArCoreTracking(
                    arCorePosition = jumpedTargetPos,
                    arCoreWorldFromCamera = jumpedTargetOri,
                    imuWorldFromCamera = jumpedTargetOri,
                    deltaTimeSeconds = 1f / 30f,
                )
        }
        assertEquals(24f, RotationMath.extractYawPitchDegrees(latest.orientation).yawDegrees, 0.5f)
        assertEquals(0.35f, latest.position.x, 0.01f)
    }

    @Test
    fun arCoreOffScreenRelocalizationSnapsImmediatelyWhenRequested() {
        val filter = AntiJumpPoseFilter()
        filter.updateArCoreTracking(
            arCorePosition = Vec3(0f, 1.5f, 0f),
            arCoreWorldFromCamera = Quaternion.IDENTITY,
            imuWorldFromCamera = Quaternion.IDENTITY,
            deltaTimeSeconds = 1f / 30f,
        )

        val relocalized = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-30.0 * PI / 180.0).toFloat())
        val snapped =
            filter.updateArCoreTracking(
                arCorePosition = Vec3(0.5f, 1.5f, -0.2f),
                arCoreWorldFromCamera = relocalized,
                imuWorldFromCamera = relocalized,
                deltaTimeSeconds = 1f / 30f,
                snapImmediately = true,
            )

        assertFalse(snapped.wasSlerpBlended)
        assertEquals(30f, RotationMath.extractYawPitchDegrees(snapped.orientation).yawDegrees, 1e-2f)
        assertEquals(0.5f, snapped.position.x, 1e-4f)
    }

    @Test
    fun pausedArCoreTrackingCarriesOrientationWithImuDeltasWhileHoldingPosition() {
        val filter = AntiJumpPoseFilter()
        val trackedPosition = Vec3(1.2f, 1.6f, -3.4f)
        val initialArCore = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-15.0 * PI / 180.0).toFloat())
        val initialImu = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-5.0 * PI / 180.0).toFloat())

        filter.updateArCoreTracking(
            arCorePosition = trackedPosition,
            arCoreWorldFromCamera = initialArCore,
            imuWorldFromCamera = initialImu,
            deltaTimeSeconds = 1f / 30f,
        )

        // User tilts up 20 deg and turns right 10 deg while ARCore drops to PAUSED.
        val imuAfterSkyPan =
            initialImu *
                Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-10.0 * PI / 180.0).toFloat()) *
                Quaternion.fromAxisAngle(Vec3.UNIT_X, (20.0 * PI / 180.0).toFloat())

        val fallback = filter.updateArCorePausedWithImuFallback(imuWorldFromCamera = imuAfterSkyPan)

        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, fallback.source)
        assertEquals(trackedPosition, fallback.position)
        val yawPitch = RotationMath.extractYawPitchDegrees(fallback.orientation)
        assertEquals(25f, yawPitch.yawDegrees, 0.2f)
        assertEquals(20f, yawPitch.pitchDegrees, 0.2f)
    }

    @Test
    fun fastNormalPanMatchedByImuHasZeroSlerpLag() {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstantSeconds = 0.12f,
                jumpBlendThresholdDegrees = 1.5f,
            )
        val dt = 1f / 30f
        val stepDegrees = 2.4f // 72 deg/s fast outdoor pan at 30 fps

        var currentYaw = 0f
        var orientation = Quaternion.IDENTITY
        filter.updateArCoreTracking(
            arCorePosition = Vec3(0f, 1.5f, 0f),
            arCoreWorldFromCamera = orientation,
            imuWorldFromCamera = orientation,
            deltaTimeSeconds = dt,
        )

        repeat(20) {
            currentYaw += stepDegrees
            orientation = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-currentYaw * PI / 180.0).toFloat())
            val pose =
                filter.updateArCoreTracking(
                    arCorePosition = Vec3(0f, 1.5f, 0f),
                    arCoreWorldFromCamera = orientation,
                    imuWorldFromCamera = orientation,
                    deltaTimeSeconds = dt,
                )
            assertFalse("Normal IMU-matched pan must not trigger slerp lag", pose.wasSlerpBlended)
            assertEquals(currentYaw, RotationMath.extractYawPitchDegrees(pose.orientation).yawDegrees, 1e-2f)
        }
    }

    @Test
    fun replayHoldPausedPoseFreezesPositionAndOrientationWhileHonoringYawNudge() {
        val filter = AntiJumpPoseFilter()
        val recordedPos = Vec3(2.5f, 1.5f, -4.0f)
        val recordedOri = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-40.0 * PI / 180.0).toFloat())

        val tracked =
            filter.updateArCoreTracking(
                arCorePosition = recordedPos,
                arCoreWorldFromCamera = recordedOri,
                imuWorldFromCamera = null,
                deltaTimeSeconds = 1f / 30f,
                yawNudgeDegrees = 0f,
                snapImmediately = true,
            )
        assertFalse(tracked.wasSlerpBlended)

        val held = filter.holdPausedPose(yawNudgeDegrees = 0f)
        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, held.source)
        assertEquals(recordedPos, held.position)
        assertEquals(40f, RotationMath.extractYawPitchDegrees(held.orientation).yawDegrees, 1e-2f)

        val nudged = filter.holdPausedPose(yawNudgeDegrees = 12f)
        assertEquals(recordedPos, nudged.position)
        assertEquals(52f, RotationMath.extractYawPitchDegrees(nudged.orientation).yawDegrees, 1e-2f)
    }

    @Test
    fun yawNudgeDuringPausedImuFallbackUpdatesDisplayedYawImmediately() {
        val filter = AntiJumpPoseFilter()
        val baseImu = Quaternion.IDENTITY
        filter.updateArCoreTracking(
            arCorePosition = Vec3(0f, 1.5f, 0f),
            arCoreWorldFromCamera = Quaternion.IDENTITY,
            imuWorldFromCamera = baseImu,
            deltaTimeSeconds = 1f / 30f,
            yawNudgeDegrees = 0f,
        )

        val nudged =
            filter.updateArCorePausedWithImuFallback(
                imuWorldFromCamera = baseImu,
                yawNudgeDegrees = 18f,
            )

        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, nudged.source)
        assertEquals(18f, RotationMath.extractYawPitchDegrees(nudged.orientation).yawDegrees, 1e-2f)
    }
}
