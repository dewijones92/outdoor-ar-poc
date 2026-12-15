package com.dewijones.outdoorar.ar.math

import kotlin.math.exp

enum class TrackingSource {
    GYRO_3DOF,
    ARCORE_TRACKING,
    ARCORE_IMU_FALLBACK,
}

data class FilteredPose(
    val position: Vec3,
    val orientation: Quaternion,
    val source: TrackingSource,
    val wasSlerpBlended: Boolean,
)

class AntiJumpPoseFilter(
    private val smoothingTimeConstantSeconds: Float = 0.12f,
    private val jumpBlendThresholdDegrees: Float = 1.5f,
) {
    private var hasInitialized = false
    private var displayedPosition = Vec3.ZERO
    private var displayedOrientation = Quaternion.IDENTITY
    private var lastRawImuOrientation: Quaternion? = null
    private var lastYawNudgeDegrees = 0f

    fun reset() {
        hasInitialized = false
        displayedPosition = Vec3.ZERO
        displayedOrientation = Quaternion.IDENTITY
        lastRawImuOrientation = null
        lastYawNudgeDegrees = 0f
    }

    fun updateGyro3Dof(
        imuWorldFromCamera: Quaternion,
        yawNudgeDegrees: Float = 0f,
    ): FilteredPose {
        val nudged = RotationMath.applyYawNudge(imuWorldFromCamera, yawNudgeDegrees)
        displayedPosition = Vec3.ZERO
        displayedOrientation = nudged
        lastRawImuOrientation = imuWorldFromCamera.normalized()
        lastYawNudgeDegrees = yawNudgeDegrees
        hasInitialized = true
        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.GYRO_3DOF,
            wasSlerpBlended = false,
        )
    }

    fun updateArCoreTracking(
        arCorePosition: Vec3,
        arCoreWorldFromCamera: Quaternion,
        imuWorldFromCamera: Quaternion?,
        deltaTimeSeconds: Float,
        yawNudgeDegrees: Float = 0f,
        snapImmediately: Boolean = false,
    ): FilteredPose {
        val targetOrientation = RotationMath.applyYawNudge(arCoreWorldFromCamera, yawNudgeDegrees)
        val previousImu = lastRawImuOrientation
        val previousNudge = lastYawNudgeDegrees
        val normalizedImu = imuWorldFromCamera?.normalized()
        if (normalizedImu != null) {
            lastRawImuOrientation = normalizedImu
        }
        lastYawNudgeDegrees = yawNudgeDegrees

        if (!hasInitialized || snapImmediately) {
            displayedPosition = arCorePosition
            displayedOrientation = targetOrientation
            hasInitialized = true
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_TRACKING,
                wasSlerpBlended = false,
            )
        }

        // Advance displayed orientation by the live IMU delta before comparing so fast normal pans do not lag.
        val nudgeDelta = yawNudgeDegrees - previousNudge
        val predictedOrientation =
            if (previousImu != null && normalizedImu != null) {
                val imuDelta = previousImu.conjugate() * normalizedImu
                RotationMath.applyYawNudge((displayedOrientation * imuDelta).normalized(), nudgeDelta)
            } else {
                RotationMath.applyYawNudge(displayedOrientation, nudgeDelta)
            }

        val angularDelta = RotationMath.angularDistanceDegrees(predictedOrientation, targetOrientation)
        val positionDelta = displayedPosition.distanceTo(arCorePosition)
        val needsBlend = angularDelta >= jumpBlendThresholdDegrees || positionDelta >= POSITION_JUMP_THRESHOLD_METERS

        if (!needsBlend) {
            displayedPosition = arCorePosition
            displayedOrientation = targetOrientation
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_TRACKING,
                wasSlerpBlended = false,
            )
        }

        val dt = deltaTimeSeconds.coerceIn(0.001f, 0.25f)
        val alpha = 1f - exp(-dt / smoothingTimeConstantSeconds.coerceAtLeast(0.01f))
        displayedPosition = displayedPosition.lerp(arCorePosition, alpha)
        displayedOrientation = predictedOrientation.slerp(targetOrientation, alpha)

        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_TRACKING,
            wasSlerpBlended = true,
        )
    }

    fun updateArCorePausedWithImuFallback(
        imuWorldFromCamera: Quaternion,
        yawNudgeDegrees: Float = 0f,
    ): FilteredPose {
        val normalizedImu = imuWorldFromCamera.normalized()
        val previousImu = lastRawImuOrientation

        if (!hasInitialized || previousImu == null) {
            displayedOrientation = RotationMath.applyYawNudge(normalizedImu, yawNudgeDegrees)
            lastRawImuOrientation = normalizedImu
            lastYawNudgeDegrees = yawNudgeDegrees
            hasInitialized = true
            return FilteredPose(
                position = displayedPosition,
                orientation = displayedOrientation,
                source = TrackingSource.ARCORE_IMU_FALLBACK,
                wasSlerpBlended = false,
            )
        }

        // Propagate camera-local IMU delta onto the last tracked world orientation while holding translation fixed.
        val imuDelta = previousImu.conjugate() * normalizedImu
        val nudgeDelta = yawNudgeDegrees - lastYawNudgeDegrees
        displayedOrientation =
            RotationMath.applyYawNudge(
                worldFromCamera = (displayedOrientation * imuDelta).normalized(),
                yawOffsetDegrees = nudgeDelta,
            )
        lastRawImuOrientation = normalizedImu
        lastYawNudgeDegrees = yawNudgeDegrees

        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_IMU_FALLBACK,
            wasSlerpBlended = false,
        )
    }

    fun holdPausedPose(yawNudgeDegrees: Float = 0f): FilteredPose {
        val nudgeDelta = yawNudgeDegrees - lastYawNudgeDegrees
        if (nudgeDelta != 0f) {
            displayedOrientation =
                RotationMath.applyYawNudge(
                    worldFromCamera = displayedOrientation,
                    yawOffsetDegrees = nudgeDelta,
                )
            lastYawNudgeDegrees = yawNudgeDegrees
        }
        return FilteredPose(
            position = displayedPosition,
            orientation = displayedOrientation,
            source = TrackingSource.ARCORE_IMU_FALLBACK,
            wasSlerpBlended = false,
        )
    }

    companion object {
        private const val POSITION_JUMP_THRESHOLD_METERS = 0.08f
    }
}
