package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.CameraLens
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker

enum class EighthWallTracking {
    NORMAL,
    LIMITED,
    ;

    companion object {
        fun of(status: String): EighthWallTracking = if (status == NORMAL.name) NORMAL else LIMITED
    }
}

object EighthWallCamera {
    val START_HEIGHT: PositiveMeters = SceneRayPicker.CAMERA_HEIGHT_ABOVE_GROUND
    val NEAR_CLIP: PositiveMeters = CameraLens.NEAR_CLIP
    val FAR_CLIP: PositiveMeters = CameraLens.FAR_CLIP

    private const val DEPTH_INTO_W = 11
    private const val LEAST_DOWNWARD = 0.05f

    // The engine's right-handed axes are ours: right +X, up +Y, and a camera that is not turned looks along -Z. A
    // projection that looks along -Z has -1 where depth goes into w, so another sign means the axes are not ours.
    fun ofOrNull(
        pose: TrackedPose,
        projection: FloatArray,
        tracking: EighthWallTracking,
    ): DeviceCamera? {
        val isUsable =
            projection.size == Mat4.SIZE && projection.all { it.isFinite() } && projection[DEPTH_INTO_W] < 0f
        if (!isUsable || !pose.position.isFinite()) return null
        return DeviceCamera(pose, projection, isPositionKnown = tracking == EighthWallTracking.NORMAL)
    }

    // The engine's ground is the plane y = 0, so the ground ahead is where the middle of the view meets that plane.
    fun groundAheadOrNull(pose: TrackedPose): Vec3? {
        val ahead = pose.orientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z)
        val height = pose.position.y
        if (ahead.y > -LEAST_DOWNWARD || height <= 0f) return null
        return (pose.position + ahead * (height / -ahead.y)).copy(y = 0f)
    }

    private fun Vec3.isFinite(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()
}
