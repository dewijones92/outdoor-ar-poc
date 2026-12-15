package com.dewijones.outdoorar.ar.math

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

@ConsistentCopyVisibility
data class UnitQuaternion private constructor(
    val x: Float,
    val y: Float,
    val z: Float,
    val w: Float,
) {
    fun length(): Float = sqrt(x * x + y * y + z * z + w * w)

    fun conjugate(): UnitQuaternion = UnitQuaternion(-x, -y, -z, w)

    fun dot(other: UnitQuaternion): Float = x * other.x + y * other.y + z * other.z + w * other.w

    operator fun times(other: UnitQuaternion): UnitQuaternion =
        fromNormalizedOrIdentity(
            x = w * other.x + x * other.w + y * other.z - z * other.y,
            y = w * other.y - x * other.z + y * other.w + z * other.x,
            z = w * other.z + x * other.y - y * other.x + z * other.w,
            w = w * other.w - x * other.x - y * other.y - z * other.z,
        )

    fun rotate(v: Vec3): Vec3 {
        val u = Vec3(x, y, z)
        val cross1 = u.cross(v)
        val cross2 = u.cross(cross1)
        return v + cross1 * (2f * w) + cross2 * 2f
    }

    fun rotate(v: UnitVec3): UnitVec3 = UnitVec3.fromOrNull(rotate(v.toVec3())) ?: v

    fun slerp(
        target: UnitQuaternion,
        fraction: Float,
    ): UnitQuaternion {
        val t = fraction.coerceIn(0f, 1f)
        var b = target
        var cosTheta = dot(b)
        if (cosTheta < 0f) {
            b = UnitQuaternion(-b.x, -b.y, -b.z, -b.w)
            cosTheta = -cosTheta
        }

        if (cosTheta > SLERP_LINEAR_THRESHOLD) {
            return fromNormalizedOrIdentity(
                x = x + (b.x - x) * t,
                y = y + (b.y - y) * t,
                z = z + (b.z - z) * t,
                w = w + (b.w - w) * t,
            )
        }

        val theta = acos(cosTheta.coerceIn(-1f, 1f))
        val sinTheta = sin(theta)
        val weightA = sin((1f - t) * theta) / sinTheta
        val weightB = sin(t * theta) / sinTheta

        return fromNormalizedOrIdentity(
            x = x * weightA + b.x * weightB,
            y = y * weightA + b.y * weightB,
            z = z * weightA + b.z * weightB,
            w = w * weightA + b.w * weightB,
        )
    }

    fun angularDistanceTo(other: UnitQuaternion): Degrees {
        // atan2 avoids float32 acos(1 - eps) precision loss for near-identical quaternions.
        val diff = conjugate() * other
        val sinHalf = sqrt(diff.x * diff.x + diff.y * diff.y + diff.z * diff.z)
        return Radians(2f * atan2(sinHalf, abs(diff.w))).toDegrees()
    }

    companion object {
        private const val EPSILON = 1e-7f
        private const val SLERP_LINEAR_THRESHOLD = 0.9995f

        val IDENTITY = UnitQuaternion(0f, 0f, 0f, 1f)

        fun fromComponentsOrNull(
            x: Float,
            y: Float,
            z: Float,
            w: Float,
        ): UnitQuaternion? {
            if (!x.isFinite() || !y.isFinite() || !z.isFinite() || !w.isFinite()) return null
            val len = sqrt(x * x + y * y + z * z + w * w)
            if (len <= EPSILON) return null
            val inv = 1f / len
            return UnitQuaternion(x * inv, y * inv, z * inv, w * inv)
        }

        fun fromNormalizedOrIdentity(
            x: Float,
            y: Float,
            z: Float,
            w: Float,
        ): UnitQuaternion = fromComponentsOrNull(x, y, z, w) ?: IDENTITY

        fun fromAxisAngle(
            axis: UnitVec3,
            angle: Radians,
        ): UnitQuaternion {
            val halfAngle = angle.value * 0.5f
            val s = sin(halfAngle)
            val c = cos(halfAngle)
            return fromNormalizedOrIdentity(
                x = axis.x * s,
                y = axis.y * s,
                z = axis.z * s,
                w = c,
            )
        }

        fun fromRotationVector(
            rx: Float,
            ry: Float,
            rz: Float,
            rw: Float? = null,
        ): UnitQuaternion {
            val w = rw ?: sqrt(max(0f, 1f - rx * rx - ry * ry - rz * rz))
            return fromNormalizedOrIdentity(rx, ry, rz, w)
        }
    }
}
