package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.AntiJumpPoseFilter
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.FilteredPose
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.TrackingInput

internal class WalkPoseFollower {
    private val filter = AntiJumpPoseFilter()
    private var shown: TrackedPose? = null
    private var previousGyro: DisplayAlignedRotation? = null
    private var previousAtMs = 0.0
    private var blendUntilMs = Double.NEGATIVE_INFINITY

    fun reset() {
        filter.reset()
        shown = null
        previousGyro = null
        blendUntilMs = Double.NEGATIVE_INFINITY
    }

    fun tracked(
        pose: TrackedPose,
        gyro: DisplayAlignedRotation?,
        atMs: Double,
    ): TrackedPose {
        val gyroJustCameBack = gyro != null && previousGyro == null
        val filtered = filter.step(arInput(pose, gyro, atMs, snap = atMs >= blendUntilMs || gyroJustCameBack))
        if (!filtered.wasSlerpBlended) blendUntilMs = Double.NEGATIVE_INFINITY
        return show(filtered, pose, gyro, atMs)
    }

    fun lost(
        orientation: DisplayAlignedRotation?,
        gyro: DisplayAlignedRotation?,
        atMs: Double,
    ): TrackedPose? {
        val held = shown ?: return null
        blendUntilMs = atMs + LONGEST_BLEND_MS
        val input =
            if (gyro != null && previousGyro != null) {
                TrackingInput.ArCoreLivePaused(liveImuOrientation = gyro)
            } else {
                arInput(held.copy(orientation = orientation ?: held.orientation), gyro, atMs, snap = true)
            }
        return show(filter.step(input), held, gyro, atMs)
    }

    private fun arInput(
        pose: TrackedPose,
        gyro: DisplayAlignedRotation?,
        atMs: Double,
        snap: Boolean,
    ): TrackingInput =
        TrackingInput.ArCoreLiveTracking(
            arCorePosition = pose.position,
            arCoreOrientation = pose.orientation,
            liveImuOrientation = gyro,
            deltaTime = Seconds.clamped(((atMs - previousAtMs) / MILLIS_PER_SECOND).toFloat()),
            snapImmediately = snap,
        )

    private fun show(
        filtered: FilteredPose,
        source: TrackedPose,
        gyro: DisplayAlignedRotation?,
        atMs: Double,
    ): TrackedPose {
        previousGyro = gyro
        previousAtMs = atMs
        return source.copy(orientation = filtered.orientation, position = filtered.position).also { shown = it }
    }

    private companion object {
        const val LONGEST_BLEND_MS = 1_000.0
        const val MILLIS_PER_SECOND = 1_000.0
    }
}
