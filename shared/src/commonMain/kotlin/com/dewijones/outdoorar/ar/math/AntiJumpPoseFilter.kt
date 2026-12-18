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
    private val jumpBlendThreshold: Degrees = DEFAULT_ORIENTATION_JUMP_THRESHOLD,
    private val minArCoreStepForJump: Degrees = DEFAULT_MIN_ARCORE_STEP_FOR_JUMP,
    private val positionJumpThreshold: Meters = DEFAULT_POSITION_JUMP_THRESHOLD,
) {
    private var hasInitialized = false
    private var isBlending = false
    private var recoveringFromPause = false
    private var displayedPosition = Vec3.ZERO
    private var displayedOrientation = DisplayAlignedRotation.IDENTITY
    private var lastRawImuOrientation: DisplayAlignedRotation? = null
    private var lastArCoreOrientation: DisplayAlignedRotation? = null
    private var lastYawNudge = Degrees.ZERO

    fun reset() {
        hasInitialized = false
        isBlending = false
        recoveringFromPause = false
        displayedPosition = Vec3.ZERO
        displayedOrientation = DisplayAlignedRotation.IDENTITY
        lastRawImuOrientation = null
        lastArCoreOrientation = null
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
        lastArCoreOrientation = null
        lastYawNudge = input.yawNudge
        isBlending = false
        recoveringFromPause = false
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
        val previousArCore = lastArCoreOrientation
        val previousNudge = lastYawNudge
        if (input.liveImuOrientation != null) {
            lastRawImuOrientation = input.liveImuOrientation
        }
        lastArCoreOrientation = input.arCoreOrientation
        lastYawNudge = input.yawNudge

        if (!hasInitialized || input.snapImmediately) {
            displayedPosition = input.arCorePosition
            displayedOrientation = targetOrientation
            hasInitialized = true
            isBlending = false
            recoveringFromPause = false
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
        val rawArCoreStep = previousArCore?.angularDistanceTo(input.arCoreOrientation) ?: Degrees.ZERO
        val needsBlend = shouldBlendArCorePose(angularDelta, rawArCoreStep, positionDelta)
        recoveringFromPause = false

        if (!needsBlend) {
            isBlending = false
            displayedPosition = input.arCorePosition
            displayedOrientation = targetOrientation
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_TRACKING,
                wasSlerpBlended = false,
            )
        }

        isBlending = true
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

    private fun shouldBlendArCorePose(
        angularDelta: Degrees,
        rawArCoreStep: Degrees,
        positionDelta: Meters,
    ): Boolean {
        if (isBlending) {
            val oriSettle = minOf(ORIENTATION_SETTLE_THRESHOLD, jumpBlendThreshold)
            val posSettle = minOf(POSITION_SETTLE_THRESHOLD, positionJumpThreshold)
            return angularDelta >= oriSettle || positionDelta >= posSettle
        }
        // Pixel 7 IMU leads camera exposure by ~33-66 ms; require ARCore itself to step sharply before blaming a snap.
        val effectiveMinArStep = minOf(minArCoreStepForJump, jumpBlendThreshold)
        val orientationJump =
            angularDelta >= jumpBlendThreshold && (recoveringFromPause || rawArCoreStep >= effectiveMinArStep)
        return orientationJump || positionDelta >= positionJumpThreshold
    }

    private fun stepArCoreLivePaused(input: TrackingInput.ArCoreLivePaused): FilteredPose {
        val previousImu = lastRawImuOrientation
        recoveringFromPause = true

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
        lastArCoreOrientation = input.recordedOrientation
        lastYawNudge = input.yawNudge
        isBlending = false
        recoveringFromPause = false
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
        private val DEFAULT_ORIENTATION_JUMP_THRESHOLD = Degrees(4.0f)
        private val DEFAULT_MIN_ARCORE_STEP_FOR_JUMP = Degrees(3.0f)
        private val DEFAULT_POSITION_JUMP_THRESHOLD = Meters(0.15f)
        private val ORIENTATION_SETTLE_THRESHOLD = Degrees(0.5f)
        private val POSITION_SETTLE_THRESHOLD = Meters(0.08f)
    }
}
