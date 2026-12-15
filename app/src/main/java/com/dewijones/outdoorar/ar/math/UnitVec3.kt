package com.dewijones.outdoorar.ar.math

import kotlin.math.sqrt

@ConsistentCopyVisibility
data class UnitVec3 private constructor(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    fun toVec3(): Vec3 = Vec3(x, y, z)

    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    operator fun unaryMinus(): UnitVec3 = UnitVec3(-x, -y, -z)

    fun dot(other: UnitVec3): Float = x * other.x + y * other.y + z * other.z

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: UnitVec3): Vec3 =
        Vec3(
            x = y * other.z - z * other.y,
            y = z * other.x - x * other.z,
            z = x * other.y - y * other.x,
        )

    companion object {
        private const val EPSILON = 1e-7f

        val UNIT_X = UnitVec3(1f, 0f, 0f)
        val UNIT_Y = UnitVec3(0f, 1f, 0f)
        val UNIT_Z = UnitVec3(0f, 0f, 1f)
        val FORWARD_NEG_Z = UnitVec3(0f, 0f, -1f)

        fun fromOrNull(v: Vec3): UnitVec3? = fromOrNull(v.x, v.y, v.z)

        fun fromOrNull(
            x: Float,
            y: Float,
            z: Float,
        ): UnitVec3? {
            if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
            val len = sqrt(x * x + y * y + z * z)
            if (len <= EPSILON) return null
            val inv = 1f / len
            return UnitVec3(x * inv, y * inv, z * inv)
        }

        fun require(v: Vec3): UnitVec3 =
            fromOrNull(v) ?: throw IllegalArgumentException("UnitVec3 requires a non-zero finite vector, got $v")
    }
}
