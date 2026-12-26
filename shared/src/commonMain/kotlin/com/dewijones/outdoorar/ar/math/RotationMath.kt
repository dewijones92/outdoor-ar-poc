package com.dewijones.outdoorar.ar.math

import kotlin.math.asin
import kotlin.math.atan2

data class YawPitch(
    val yaw: Degrees,
    val pitch: Degrees,
)

object RotationMath {
    // Maps Android sensor world (East +X, North +Y, Up +Z) into OpenGL world (Right +X, Up +Y, Forward -Z).
    private val ANDROID_WORLD_TO_OPENGL_WORLD =
        UnitQuaternion.fromAxisAngle(
            axis = UnitVec3.UNIT_X,
            angle = Degrees(-90f).toRadians(),
        )

    fun toDisplayAligned(
        sensorRotation: SensorWorldRotation,
        displayRotation: DisplayRotation,
        yawNudge: Degrees = Degrees.ZERO,
    ): DisplayAlignedRotation {
        val screenRemapped = remapDisplayRotation(sensorRotation.quaternion, displayRotation)
        val openGlWorld = DisplayAlignedRotation(ANDROID_WORLD_TO_OPENGL_WORLD * screenRemapped)
        return applyYawNudge(openGlWorld, yawNudge)
    }

    fun remapDisplayRotation(
        sensorQuaternion: UnitQuaternion,
        displayRotation: DisplayRotation,
    ): UnitQuaternion {
        if (displayRotation == DisplayRotation.ROTATION_0) return sensorQuaternion
        // Post-multiply by inverse screen-to-device Z rotation so camera -Z stays upright in any orientation.
        val screenCorrection =
            UnitQuaternion.fromAxisAngle(
                axis = UnitVec3.UNIT_Z,
                angle = (-displayRotation.degrees).toRadians(),
            )
        return sensorQuaternion * screenCorrection
    }

    fun applyYawNudge(
        orientation: DisplayAlignedRotation,
        yawOffset: Degrees,
    ): DisplayAlignedRotation {
        if (yawOffset == Degrees.ZERO) return orientation
        val yawRotation =
            UnitQuaternion.fromAxisAngle(
                axis = UnitVec3.UNIT_Y,
                angle = (-yawOffset).toRadians(),
            )
        return DisplayAlignedRotation(yawRotation * orientation.quaternion)
    }

    fun toOpenGlViewMatrix(orientation: DisplayAlignedRotation): FloatArray {
        val q = orientation.quaternion.conjugate()
        val xx = q.x * q.x
        val yy = q.y * q.y
        val zz = q.z * q.z
        val xy = q.x * q.y
        val xz = q.x * q.z
        val yz = q.y * q.z
        val wx = q.w * q.x
        val wy = q.w * q.y
        val wz = q.w * q.z

        // Column-major 4x4 OpenGL view matrix (cameraFromWorld = inverse(worldFromCamera)).
        return floatArrayOf(
            1f - 2f * (yy + zz),
            2f * (xy + wz),
            2f * (xz - wy),
            0f,
            2f * (xy - wz),
            1f - 2f * (xx + zz),
            2f * (yz + wx),
            0f,
            2f * (xz + wy),
            2f * (yz - wx),
            1f - 2f * (xx + yy),
            0f,
            0f,
            0f,
            0f,
            1f,
        )
    }

    // view = R^-1 * T(-position), so the last column is R^-1 * -position.
    fun toOpenGlViewMatrix(pose: TrackedPose): FloatArray {
        val shift = pose.orientation.quaternion.conjugate().rotate(-pose.position)
        return toOpenGlViewMatrix(pose.orientation).apply {
            this[12] = shift.x
            this[13] = shift.y
            this[14] = shift.z
        }
    }

    fun headingBetween(
        reference: DisplayAlignedRotation,
        tracked: DisplayAlignedRotation,
    ): Degrees {
        val trackedToReference = reference.quaternion * tracked.quaternion.conjugate()
        return Radians(-2f * atan2(trackedToReference.y, trackedToReference.w)).toDegrees().normalizedSigned()
    }

    fun extractYawPitch(orientation: DisplayAlignedRotation): YawPitch {
        val forward = orientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z)
        val yawRad = Radians(atan2(forward.x, -forward.z))
        val pitchRad = Radians(asin(forward.y.coerceIn(-1f, 1f)))
        return YawPitch(
            yaw = yawRad.toDegrees().normalizedSigned(),
            pitch = pitchRad.toDegrees(),
        )
    }
}
