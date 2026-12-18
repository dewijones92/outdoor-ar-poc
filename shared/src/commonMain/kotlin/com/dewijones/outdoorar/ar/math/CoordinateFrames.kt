package com.dewijones.outdoorar.ar.math

import kotlin.jvm.JvmInline

// Raw rotation in Android sensor ENU world frame (East +X, North +Y, Sky +Z) prior to display remapping.
@JvmInline
value class SensorWorldRotation(val quaternion: UnitQuaternion) {
    companion object {
        val IDENTITY = SensorWorldRotation(UnitQuaternion.IDENTITY)
    }
}

// Display-remapped OpenGL right-handed world-from-camera orientation (Right +X, Up +Y, Forward -Z).
@JvmInline
value class DisplayAlignedRotation(val quaternion: UnitQuaternion) {
    fun angularDistanceTo(other: DisplayAlignedRotation): Degrees = quaternion.angularDistanceTo(other.quaternion)

    fun slerp(
        target: DisplayAlignedRotation,
        fraction: Float,
    ): DisplayAlignedRotation = DisplayAlignedRotation(quaternion.slerp(target.quaternion, fraction))

    companion object {
        val IDENTITY = DisplayAlignedRotation(UnitQuaternion.IDENTITY)
    }
}

data class TrackedPose(
    val orientation: DisplayAlignedRotation,
    val position: Vec3,
    val sensorTimestampNanos: Long? = null,
)
