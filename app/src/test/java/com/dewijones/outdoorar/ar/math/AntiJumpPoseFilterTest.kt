package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AntiJumpPoseFilterTest {
    @Test
    fun gyro3DofModeAppliesYawNudgeAndKeepsOriginPosition() {
        val filter = AntiJumpPoseFilter()
        val rawImu = yawRotation(Degrees(10f))

        val pose =
            filter.step(
                TrackingInput.Gyro3Dof(
                    imuOrientation = rawImu,
                    yawNudge = Degrees(25f),
                ),
            )

        assertEquals(TrackingSource.GYRO_3DOF, pose.source)
        assertEquals(Vec3.ZERO, pose.position)
        assertFalse(pose.wasSlerpBlended)
        assertEquals(35f, RotationMath.extractYawPitch(pose.orientation).yaw.value, 1e-2f)
    }

    @Test
    fun arCoreLoopClosureJumpIsSlerpBlendedInsteadOfSingleFrameSnap() {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstant = Seconds.require(0.12f),
                jumpBlendThreshold = Degrees(1.5f),
            )
        val dt = Seconds.require(1f / 30f)
        val initialOri = DisplayAlignedRotation.IDENTITY
        val firstPose =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3(0f, 1.5f, 0f),
                    arCoreOrientation = initialOri,
                    liveImuOrientation = initialOri,
                    deltaTime = dt,
                ),
            )
        assertFalse(firstPose.wasSlerpBlended)

        val jumpedTargetOri = yawRotation(Degrees(24f))
        val jumpedTargetPos = Vec3(0.35f, 1.5f, 0f)

        val blended =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = jumpedTargetPos,
                    arCoreOrientation = jumpedTargetOri,
                    liveImuOrientation = initialOri,
                    deltaTime = dt,
                ),
            )

        assertEquals(TrackingSource.ARCORE_TRACKING, blended.source)
        assertTrue(blended.wasSlerpBlended)
        val yawAfterOneFrame = RotationMath.extractYawPitch(blended.orientation).yaw.value
        assertTrue("Expected partial blend, got $yawAfterOneFrame", yawAfterOneFrame in 2f..12f)
        assertTrue(blended.position.x in 0.03f..0.2f)

        var latest = blended
        repeat(40) {
            latest =
                filter.step(
                    TrackingInput.ArCoreLiveTracking(
                        arCorePosition = jumpedTargetPos,
                        arCoreOrientation = jumpedTargetOri,
                        liveImuOrientation = jumpedTargetOri,
                        deltaTime = dt,
                    ),
                )
        }
        assertEquals(24f, RotationMath.extractYawPitch(latest.orientation).yaw.value, 0.5f)
        assertEquals(0.35f, latest.position.x, 0.01f)
    }

    @Test
    fun arCoreOffScreenRelocalizationSnapsImmediatelyWhenRequested() {
        val filter = AntiJumpPoseFilter()
        val dt = Seconds.require(1f / 30f)
        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3(0f, 1.5f, 0f),
                arCoreOrientation = DisplayAlignedRotation.IDENTITY,
                liveImuOrientation = DisplayAlignedRotation.IDENTITY,
                deltaTime = dt,
            ),
        )

        val relocalized = yawRotation(Degrees(30f))
        val snapped =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3(0.5f, 1.5f, -0.2f),
                    arCoreOrientation = relocalized,
                    liveImuOrientation = relocalized,
                    deltaTime = dt,
                    snapImmediately = true,
                ),
            )

        assertFalse(snapped.wasSlerpBlended)
        assertEquals(30f, RotationMath.extractYawPitch(snapped.orientation).yaw.value, 1e-2f)
        assertEquals(0.5f, snapped.position.x, 1e-4f)
    }

    @Test
    fun pausedArCoreTrackingCarriesOrientationWithImuDeltasWhileHoldingPosition() {
        val filter = AntiJumpPoseFilter()
        val trackedPosition = Vec3(1.2f, 1.6f, -3.4f)
        val initialArCore = yawRotation(Degrees(15f))
        val initialImu = yawRotation(Degrees(5f))

        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = trackedPosition,
                arCoreOrientation = initialArCore,
                liveImuOrientation = initialImu,
                deltaTime = Seconds.require(1f / 30f),
            ),
        )

        val imuAfterSkyPan =
            DisplayAlignedRotation(
                initialImu.quaternion *
                    UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Degrees(-10f).toRadians()) *
                    UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(20f).toRadians()),
            )

        val fallback =
            filter.step(
                TrackingInput.ArCoreLivePaused(liveImuOrientation = imuAfterSkyPan),
            )

        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, fallback.source)
        assertEquals(trackedPosition, fallback.position)
        val yawPitch = RotationMath.extractYawPitch(fallback.orientation)
        assertEquals(25f, yawPitch.yaw.value, 0.2f)
        assertEquals(20f, yawPitch.pitch.value, 0.2f)
    }

    @Test
    fun fastNormalPanMatchedByImuHasZeroSlerpLag() {
        val filter =
            AntiJumpPoseFilter(
                smoothingTimeConstant = Seconds.require(0.12f),
                jumpBlendThreshold = Degrees(1.5f),
            )
        val dt = Seconds.require(1f / 30f)
        val stepDegrees = Degrees(2.4f) // 72 deg/s fast outdoor pan at 30 fps

        var currentYaw = Degrees.ZERO
        var orientation = DisplayAlignedRotation.IDENTITY
        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3(0f, 1.5f, 0f),
                arCoreOrientation = orientation,
                liveImuOrientation = orientation,
                deltaTime = dt,
            ),
        )

        repeat(20) {
            currentYaw += stepDegrees
            orientation = yawRotation(currentYaw)
            val pose =
                filter.step(
                    TrackingInput.ArCoreLiveTracking(
                        arCorePosition = Vec3(0f, 1.5f, 0f),
                        arCoreOrientation = orientation,
                        liveImuOrientation = orientation,
                        deltaTime = dt,
                    ),
                )
            assertFalse("Normal IMU-matched pan must not trigger slerp lag", pose.wasSlerpBlended)
            assertEquals(currentYaw.value, RotationMath.extractYawPitch(pose.orientation).yaw.value, 1e-2f)
        }
    }

    @Test
    fun replayFrameInputsStayIsolatedFromLiveImuAndHonorYawNudge() {
        val filter = AntiJumpPoseFilter()
        val recordedPos = Vec3(2.5f, 1.5f, -4.0f)
        val recordedOri = yawRotation(Degrees(40f))

        val tracked =
            filter.step(
                TrackingInput.ReplayFrameTracking(
                    recordedPosition = recordedPos,
                    recordedOrientation = recordedOri,
                    yawNudge = Degrees.ZERO,
                ),
            )
        assertFalse(tracked.wasSlerpBlended)
        assertEquals(40f, RotationMath.extractYawPitch(tracked.orientation).yaw.value, 1e-2f)

        val held = filter.step(TrackingInput.ReplayFramePaused(yawNudge = Degrees.ZERO))
        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, held.source)
        assertEquals(recordedPos, held.position)
        assertEquals(40f, RotationMath.extractYawPitch(held.orientation).yaw.value, 1e-2f)

        val nudged = filter.step(TrackingInput.ReplayFramePaused(yawNudge = Degrees(12f)))
        assertEquals(recordedPos, nudged.position)
        assertEquals(52f, RotationMath.extractYawPitch(nudged.orientation).yaw.value, 1e-2f)
    }

    @Test
    fun yawNudgeDuringPausedImuFallbackUpdatesDisplayedYawImmediately() {
        val filter = AntiJumpPoseFilter()
        val baseImu = DisplayAlignedRotation.IDENTITY
        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3(0f, 1.5f, 0f),
                arCoreOrientation = DisplayAlignedRotation.IDENTITY,
                liveImuOrientation = baseImu,
                deltaTime = Seconds.require(1f / 30f),
                yawNudge = Degrees.ZERO,
            ),
        )

        val nudged =
            filter.step(
                TrackingInput.ArCoreLivePaused(
                    liveImuOrientation = baseImu,
                    yawNudge = Degrees(18f),
                ),
            )

        assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, nudged.source)
        assertEquals(18f, RotationMath.extractYawPitch(nudged.orientation).yaw.value, 1e-2f)
    }

    @Test
    fun pixel7ImuPhaseLeadDuringFastTurnStartDoesNotTriggerFalseSlerp() {
        val filter = AntiJumpPoseFilter()
        val dt = Seconds.require(1f / 30f)
        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3(0f, 1.5f, 0f),
                arCoreOrientation = DisplayAlignedRotation.IDENTITY,
                liveImuOrientation = DisplayAlignedRotation.IDENTITY,
                deltaTime = dt,
            ),
        )

        // Mirrors real Pixel 7 turn-start exposure lead: IMU jumps 8.1 deg while camera pose steps 1.4 deg.
        val pose =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3(0.01f, 1.5f, 0f),
                    arCoreOrientation = yawRotation(Degrees(1.4f)),
                    liveImuOrientation = yawRotation(Degrees(8.1f)),
                    deltaTime = dt,
                ),
            )

        assertFalse("Camera-vs-IMU exposure lead must not trigger false slerp", pose.wasSlerpBlended)
        assertEquals(1.4f, RotationMath.extractYawPitch(pose.orientation).yaw.value, 1e-2f)
    }

    @Test
    fun stationaryRelocalizationSnapBlendsSmoothlyUntilSettled() {
        val filter = AntiJumpPoseFilter()
        val dt = Seconds.require(1f / 30f)
        val origin = DisplayAlignedRotation.IDENTITY
        filter.step(
            TrackingInput.ArCoreLiveTracking(
                arCorePosition = Vec3.ZERO,
                arCoreOrientation = origin,
                liveImuOrientation = origin,
                deltaTime = dt,
            ),
        )

        val snappedTarget = yawRotation(Degrees(4.5f))
        val frame1 =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3.ZERO,
                    arCoreOrientation = snappedTarget,
                    liveImuOrientation = origin,
                    deltaTime = dt,
                ),
            )
        assertTrue("Genuine 4.5 deg stationary snap must start slerp blending", frame1.wasSlerpBlended)

        // On frame 2 ARCore holds the new pose (rawArCoreStep == 0), yet blend must continue smoothly via hysteresis.
        val frame2 =
            filter.step(
                TrackingInput.ArCoreLiveTracking(
                    arCorePosition = Vec3.ZERO,
                    arCoreOrientation = snappedTarget,
                    liveImuOrientation = origin,
                    deltaTime = dt,
                ),
            )
        assertTrue("Active slerp blend must continue smoothly instead of snapping on frame 2", frame2.wasSlerpBlended)

        var latest = frame2
        repeat(30) {
            latest =
                filter.step(
                    TrackingInput.ArCoreLiveTracking(
                        arCorePosition = Vec3.ZERO,
                        arCoreOrientation = snappedTarget,
                        liveImuOrientation = origin,
                        deltaTime = dt,
                    ),
                )
        }
        assertFalse("Filter must exit blending once settled within threshold", latest.wasSlerpBlended)
        assertEquals(4.5f, RotationMath.extractYawPitch(latest.orientation).yaw.value, 1e-2f)
    }

    private fun yawRotation(yaw: Degrees): DisplayAlignedRotation =
        DisplayAlignedRotation(
            UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, (-yaw).toRadians()),
        )
}
