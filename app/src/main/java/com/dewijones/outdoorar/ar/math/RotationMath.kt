package com.dewijones.outdoorar.ar.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

data class YawPitch(
    val yawDegrees: Float,
    val pitchDegrees: Float,
)

object RotationMath {
    private const val DEG_TO_RAD = (PI / 180.0).toFloat()
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()

    // Maps Android sensor world (East +X, North +Y, Up +Z) into OpenGL world (Right +X, Up +Y, Forward -Z).
    private val ANDROID_WORLD_TO_OPENGL_WORLD =
        Quaternion.fromAxisAngle(
            axis = Vec3.UNIT_X,
            angleRadians = (-90f) * DEG_TO_RAD,
        )

    fun normalizeQuaternion(q: Quaternion): Quaternion = q.normalized()

    fun multiplyQuaternions(
        a: Quaternion,
        b: Quaternion,
    ): Quaternion = (a * b).normalized()

    fun slerpQuaternion(
        from: Quaternion,
        to: Quaternion,
        fraction: Float,
    ): Quaternion = from.slerp(to, fraction)

    fun rotationVectorToQuaternion(
        rx: Float,
        ry: Float,
        rz: Float,
        rw: Float? = null,
    ): Quaternion {
        val w = rw ?: sqrt(max(0f, 1f - rx * rx - ry * ry - rz * rz))
        return Quaternion(rx, ry, rz, w).normalized()
    }

    fun androidRotationVectorToOpenGlWorld(
        sensorQuaternion: Quaternion,
        displayRotationDegrees: Int,
        yawNudgeDegrees: Float = 0f,
    ): Quaternion {
        val screenRemapped = remapDisplayRotation(sensorQuaternion, displayRotationDegrees)
        val openGlWorld = ANDROID_WORLD_TO_OPENGL_WORLD * screenRemapped
        return applyYawNudge(openGlWorld, yawNudgeDegrees)
    }

    fun remapDisplayRotation(
        sensorQuaternion: Quaternion,
        displayRotationDegrees: Int,
    ): Quaternion {
        val normalizedDegrees = ((displayRotationDegrees % 360) + 360) % 360
        if (normalizedDegrees == 0) return sensorQuaternion.normalized()
        // Post-multiply by the inverse screen-to-device Z rotation so camera -Z stays upright in any orientation.
        val screenCorrection =
            Quaternion.fromAxisAngle(
                axis = Vec3.UNIT_Z,
                angleRadians = (-normalizedDegrees.toFloat()) * DEG_TO_RAD,
            )
        return (sensorQuaternion * screenCorrection).normalized()
    }

    fun applyYawNudge(
        worldFromCamera: Quaternion,
        yawOffsetDegrees: Float,
    ): Quaternion {
        if (yawOffsetDegrees == 0f) return worldFromCamera.normalized()
        val yawRotation =
            Quaternion.fromAxisAngle(
                axis = Vec3.UNIT_Y,
                angleRadians = (-yawOffsetDegrees) * DEG_TO_RAD,
            )
        return (yawRotation * worldFromCamera).normalized()
    }

    fun quaternionToOpenGlViewMatrix(worldFromCamera: Quaternion): FloatArray {
        val q = worldFromCamera.normalized().conjugate()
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

    fun extractYawPitchDegrees(worldFromCamera: Quaternion): YawPitch {
        val forward = worldFromCamera.normalized().rotate(Vec3(0f, 0f, -1f))
        val yawRad = atan2(forward.x, -forward.z)
        val pitchRad = asin(forward.y.coerceIn(-1f, 1f))
        return YawPitch(
            yawDegrees = normalizeSignedAngleDegrees(yawRad * RAD_TO_DEG),
            pitchDegrees = pitchRad * RAD_TO_DEG,
        )
    }

    fun angularDistanceDegrees(
        a: Quaternion,
        b: Quaternion,
    ): Float {
        val dot = abs(a.normalized().dot(b.normalized())).coerceIn(0f, 1f)
        return 2f * acos(dot) * RAD_TO_DEG
    }

    fun normalizeSignedAngleDegrees(angleDegrees: Float): Float {
        var normalized = ((angleDegrees + 180f) % 360f + 360f) % 360f - 180f
        if (normalized == -180f) {
            normalized = 180f
        }
        return normalized
    }
}
