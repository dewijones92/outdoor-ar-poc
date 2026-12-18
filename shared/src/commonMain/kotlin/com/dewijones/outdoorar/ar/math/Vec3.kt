package com.dewijones.outdoorar.ar.math

import kotlin.math.cos
import kotlin.math.sin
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

    fun distanceMetersTo(other: Vec3): Meters = Meters(distanceTo(other))

    fun toUnitOrNull(): UnitVec3? = UnitVec3.fromOrNull(this)

    fun turnedClockwise(heading: Degrees): Vec3 {
        val radians = heading.toRadians().value
        val c = cos(radians)
        val s = sin(radians)
        return Vec3(
            x = x * c - z * s,
            y = y,
            z = x * s + z * c,
        )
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
        val ZERO = Vec3(0f, 0f, 0f)
    }
}
