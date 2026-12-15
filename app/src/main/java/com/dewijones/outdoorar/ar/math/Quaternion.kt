package com.dewijones.outdoorar.ar.math

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Quaternion(
    val x: Float,
    val y: Float,
    val z: Float,
    val w: Float,
) {
    fun lengthSquared(): Float = x * x + y * y + z * z + w * w

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Quaternion {
        val len = length()
        if (len <= EPSILON) return IDENTITY
        val inv = 1f / len
        return Quaternion(x * inv, y * inv, z * inv, w * inv)
    }

    fun conjugate(): Quaternion = Quaternion(-x, -y, -z, w)

    fun dot(other: Quaternion): Float = x * other.x + y * other.y + z * other.z + w * other.w

    operator fun times(other: Quaternion): Quaternion =
        Quaternion(
            x = w * other.x + x * other.w + y * other.z - z * other.y,
            y = w * other.y - x * other.z + y * other.w + z * other.x,
            z = w * other.z + x * other.y - y * other.x + z * other.w,
            w = w * other.w - x * other.x - y * other.y - z * other.z,
        )

    fun rotate(v: Vec3): Vec3 {
        val q = normalized()
        val u = Vec3(q.x, q.y, q.z)
        val cross1 = u.cross(v)
        val cross2 = u.cross(cross1)
        return v + cross1 * (2f * q.w) + cross2 * 2f
    }

    fun slerp(
        target: Quaternion,
        fraction: Float,
    ): Quaternion {
        val t = fraction.coerceIn(0f, 1f)
        val a = normalized()
        var b = target.normalized()

        var cosTheta = a.dot(b)
        if (cosTheta < 0f) {
            b = Quaternion(-b.x, -b.y, -b.z, -b.w)
            cosTheta = -cosTheta
        }

        if (cosTheta > SLERP_LINEAR_THRESHOLD) {
            return Quaternion(
                x = a.x + (b.x - a.x) * t,
                y = a.y + (b.y - a.y) * t,
                z = a.z + (b.z - a.z) * t,
                w = a.w + (b.w - a.w) * t,
            ).normalized()
        }

        val theta = acos(cosTheta.coerceIn(-1f, 1f))
        val sinTheta = sin(theta)
        val weightA = sin((1f - t) * theta) / sinTheta
        val weightB = sin(t * theta) / sinTheta

        return Quaternion(
            x = a.x * weightA + b.x * weightB,
            y = a.y * weightA + b.y * weightB,
            z = a.z * weightA + b.z * weightB,
            w = a.w * weightA + b.w * weightB,
        ).normalized()
    }

    companion object {
        private const val EPSILON = 1e-7f
        private const val SLERP_LINEAR_THRESHOLD = 0.9995f

        val IDENTITY = Quaternion(0f, 0f, 0f, 1f)

        fun fromAxisAngle(
            axis: Vec3,
            angleRadians: Float,
        ): Quaternion {
            val unitAxis = axis.normalized()
            if (unitAxis == Vec3.ZERO) return IDENTITY
            val halfAngle = angleRadians * 0.5f
            val s = sin(halfAngle)
            val c = cos(halfAngle)
            return Quaternion(
                x = unitAxis.x * s,
                y = unitAxis.y * s,
                z = unitAxis.z * s,
                w = c,
            ).normalized()
        }
    }
}
