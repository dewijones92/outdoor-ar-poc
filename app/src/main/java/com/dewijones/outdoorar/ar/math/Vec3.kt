package com.dewijones.outdoorar.ar.math

import kotlin.math.sqrt

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)

    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    operator fun unaryMinus(): Vec3 = Vec3(-x, -y, -z)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 =
        Vec3(
            x = y * other.z - z * other.y,
            y = z * other.x - x * other.z,
            z = x * other.y - y * other.x,
        )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun normalized(): Vec3 {
        val len = length()
        if (len <= EPSILON) return ZERO
        val inv = 1f / len
        return Vec3(x * inv, y * inv, z * inv)
    }

    fun lerp(
        target: Vec3,
        fraction: Float,
    ): Vec3 {
        val t = fraction.coerceIn(0f, 1f)
        return Vec3(
            x = x + (target.x - x) * t,
            y = y + (target.y - y) * t,
            z = z + (target.z - z) * t,
        )
    }

    companion object {
        private const val EPSILON = 1e-7f

        val ZERO = Vec3(0f, 0f, 0f)
        val UNIT_X = Vec3(1f, 0f, 0f)
        val UNIT_Y = Vec3(0f, 1f, 0f)
        val UNIT_Z = Vec3(0f, 0f, 1f)
    }
}
