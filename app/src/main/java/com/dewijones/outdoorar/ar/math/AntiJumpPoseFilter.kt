package com.dewijones.outdoorar.ar.math

import kotlin.math.exp

enum class TrackingSource {
    GYRO_3DOF,
    ARCORE_TRACKING,
    ARCORE_IMU_FALLBACK,
}

data class FilteredPose(
    val position: Vec3,
    val orientation: DisplayAlignedRotation,
    val source: TrackingSource,
    val wasSlerpBlended: Boolean,
)

sealed interface TrackingInput {
    data class Gyro3Dof(
        val imuOrientation: DisplayAlignedRotation,
        val yawNudge: Degrees = Degrees.ZERO,
    ) : TrackingInput

    data class ArCoreLiveTracking(
        val arCorePosition: Vec3,
        val arCoreOrientation: DisplayAlignedRotation,
        val liveImuOrientation: DisplayAlignedRotation?,
        val deltaTime: Seconds,
        val yawNudge: Degrees = Degrees.ZERO,
        val snapImmediately: Boolean = false,
    ) : TrackingInput

    data class ArCoreLivePaused(
        val liveImuOrientation: DisplayAlignedRotation,
        val yawNudge: Degrees = Degrees.ZERO,
    ) : TrackingInput

    // Replay frame inputs deliberately omit any liveImu field so desk IMU cannot contaminate MP4 replay.
    data class ReplayFrameTracking(
        val recordedPosition: Vec3,
        val recordedOrientation: DisplayAlignedRotation,
        val yawNudge: Degrees = Degrees.ZERO,
    ) : TrackingInput

    data class ReplayFramePaused(
        val yawNudge: Degrees = Degrees.ZERO,
    ) : TrackingInput
}

class AntiJumpPoseFilter(
    private val smoothingTimeConstant: Seconds = Seconds.require(0.12f),
    private val jumpBlendThreshold: Degrees = Degrees(1.5f),
) {
    private var hasInitialized = false
    private var displayedPosition = Vec3.ZERO
    private var displayedOrientation = DisplayAlignedRotation.IDENTITY
    private var lastRawImuOrientation: DisplayAlignedRotation? = null
    private var lastYawNudge = Degrees.ZERO

    fun reset() {
        hasInitialized = false
        displayedPosition = Vec3.ZERO
        displayedOrientation = DisplayAlignedRotation.IDENTITY
        lastRawImuOrientation = null
        lastYawNudge = Degrees.ZERO
    }

    fun step(input: TrackingInput): FilteredPose =
        when (input) {
            is TrackingInput.Gyro3Dof -> stepGyro3Dof(input)
            is TrackingInput.ArCoreLiveTracking -> stepArCoreLiveTracking(input)
            is TrackingInput.ArCoreLivePaused -> stepArCoreLivePaused(input)
            is TrackingInput.ReplayFrameTracking -> stepReplayTracking(input)
            is TrackingInput.ReplayFramePaused -> stepReplayPaused(input)
        }

    private fun stepGyro3Dof(input: TrackingInput.Gyro3Dof): FilteredPose {
        val nudged = RotationMath.applyYawNudge(input.imuOrientation, input.yawNudge)
        displayedPosition = Vec3.ZERO
        displayedOrientation = nudged
        lastRawImuOrientation = input.imuOrientation
        lastYawNudge = input.yawNudge
        hasInitialized = true
        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.GYRO_3DOF,
            wasSlerpBlended = false,
        )
    }

    private fun stepArCoreLiveTracking(input: TrackingInput.ArCoreLiveTracking): FilteredPose {
        val targetOrientation = RotationMath.applyYawNudge(input.arCoreOrientation, input.yawNudge)
        val previousImu = lastRawImuOrientation
        val previousNudge = lastYawNudge
        if (input.liveImuOrientation != null) {
            lastRawImuOrientation = input.liveImuOrientation
        }
        lastYawNudge = input.yawNudge

        if (!hasInitialized || input.snapImmediately) {
            displayedPosition = input.arCorePosition
            displayedOrientation = targetOrientation
            hasInitialized = true
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_TRACKING,
                wasSlerpBlended = false,
            )
        }

        // Advance displayed orientation by live IMU delta before comparing so fast normal pans do not lag.
        val nudgeDelta = input.yawNudge - previousNudge
        val predictedOrientation =
            if (previousImu != null && input.liveImuOrientation != null) {
                val imuDelta = previousImu.quaternion.conjugate() * input.liveImuOrientation.quaternion
                RotationMath.applyYawNudge(
                    DisplayAlignedRotation(displayedOrientation.quaternion * imuDelta),
                    nudgeDelta,
                )
            } else {
                RotationMath.applyYawNudge(displayedOrientation, nudgeDelta)
            }

        val angularDelta = predictedOrientation.angularDistanceTo(targetOrientation)
        val positionDelta = displayedPosition.distanceMetersTo(input.arCorePosition)
        val needsBlend = angularDelta >= jumpBlendThreshold || positionDelta >= POSITION_JUMP_THRESHOLD

        if (!needsBlend) {
            displayedPosition = input.arCorePosition
            displayedOrientation = targetOrientation
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_TRACKING,
                wasSlerpBlended = false,
            )
        }

        val dt = input.deltaTime.value.coerceIn(0.001f, 0.25f)
        val alpha = 1f - exp(-dt / smoothingTimeConstant.value.coerceAtLeast(0.01f))
        displayedPosition = displayedPosition.lerp(input.arCorePosition, alpha)
        displayedOrientation = predictedOrientation.slerp(targetOrientation, alpha)

        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_TRACKING,
            wasSlerpBlended = true,
        )
    }

    private fun stepArCoreLivePaused(input: TrackingInput.ArCoreLivePaused): FilteredPose {
        val previousImu = lastRawImuOrientation

        if (!hasInitialized || previousImu == null) {
            displayedOrientation = RotationMath.applyYawNudge(input.liveImuOrientation, input.yawNudge)
            lastRawImuOrientation = input.liveImuOrientation
            lastYawNudge = input.yawNudge
            hasInitialized = true
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_IMU_FALLBACK,
                wasSlerpBlended = false,
            )
        }

        val imuDelta = previousImu.quaternion.conjugate() * input.liveImuOrientation.quaternion
        val nudgeDelta = input.yawNudge - lastYawNudge
        displayedOrientation =
            RotationMath.applyYawNudge(
                orientation = DisplayAlignedRotation(displayedOrientation.quaternion * imuDelta),
                yawOffset = nudgeDelta,
            )
        lastRawImuOrientation = input.liveImuOrientation
        lastYawNudge = input.yawNudge

        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_IMU_FALLBACK,
            wasSlerpBlended = false,
        )
    }

    private fun stepReplayTracking(input: TrackingInput.ReplayFrameTracking): FilteredPose {
        displayedPosition = input.recordedPosition
        displayedOrientation = RotationMath.applyYawNudge(input.recordedOrientation, input.yawNudge)
        lastRawImuOrientation = null
        lastYawNudge = input.yawNudge
        hasInitialized = true
        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_TRACKING,
            wasSlerpBlended = false,
        )
    }

    private fun stepReplayPaused(input: TrackingInput.ReplayFramePaused): FilteredPose {
        val nudgeDelta = input.yawNudge - lastYawNudge
        if (nudgeDelta != Degrees.ZERO) {
            displayedOrientation = RotationMath.applyYawNudge(displayedOrientation, nudgeDelta)
            lastYawNudge = input.yawNudge
        }
        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_IMU_FALLBACK,
            wasSlerpBlended = false,
        )
    }

    companion object {
        private val POSITION_JUMP_THRESHOLD = Meters(0.08f)
    }
}
