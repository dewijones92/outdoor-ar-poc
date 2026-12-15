package com.dewijones.outdoorar.ar.math

import kotlin.math.PI
import kotlin.math.acos

data class CameraRay(
    val origin: Vec3,
    val direction: Vec3,
)

sealed interface TriangulationResult {
    data class Success(
        val point: Vec3,
        val distanceFromSecondCameraMeters: Float,
        val baselineMeters: Float,
        val parallaxAngleDegrees: Float,
        val raySeparationMeters: Float,
    ) : TriangulationResult

    data class InsufficientParallax(
        val baselineMeters: Float,
        val parallaxAngleDegrees: Float,
    ) : TriangulationResult

    data class DivergingRays(
        val t1: Float,
        val t2: Float,
    ) : TriangulationResult
}

object TwoRayTriangulator {
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()
    private const val DENOM_EPSILON = 1e-6f

    fun triangulate(
        firstRay: CameraRay,
        secondRay: CameraRay,
        minBaselineMeters: Float = 0.25f,
        minParallaxDegrees: Float = 1.5f,
        maxRaySeparationMeters: Float = 2.0f,
    ): TriangulationResult {
        val d1 = firstRay.direction.normalized()
        val d2 = secondRay.direction.normalized()
        val baselineVec = secondRay.origin - firstRay.origin
        val baselineMeters = baselineVec.length()

        val hasZeroDirection = d1 == Vec3.ZERO || d2 == Vec3.ZERO
        val cosAngle = d1.dot(d2).coerceIn(-1f, 1f)
        val parallaxAngleDegrees = if (hasZeroDirection) 0f else acos(cosAngle) * RAD_TO_DEG
        val denom = 1f - cosAngle * cosAngle
        val hasInsufficientParallax =
            baselineMeters < minBaselineMeters ||
                parallaxAngleDegrees < minParallaxDegrees ||
                denom <= DENOM_EPSILON

        if (hasZeroDirection || hasInsufficientParallax) {
            return TriangulationResult.InsufficientParallax(
                baselineMeters = baselineMeters,
                parallaxAngleDegrees = parallaxAngleDegrees,
            )
        }

        val w0 = firstRay.origin - secondRay.origin
        val d = d1.dot(w0)
        val e = d2.dot(w0)

        val t1 = (cosAngle * e - d) / denom
        val t2 = (e - cosAngle * d) / denom

        if (t1 <= 0f || t2 <= 0f) {
            return TriangulationResult.DivergingRays(t1 = t1, t2 = t2)
        }

        val pointOnFirst = firstRay.origin + d1 * t1
        val pointOnSecond = secondRay.origin + d2 * t2
        val raySeparationMeters = pointOnFirst.distanceTo(pointOnSecond)

        return if (raySeparationMeters > maxRaySeparationMeters) {
            TriangulationResult.DivergingRays(t1 = t1, t2 = t2)
        } else {
            val midpoint = (pointOnFirst + pointOnSecond) * 0.5f
            TriangulationResult.Success(
                point = midpoint,
                distanceFromSecondCameraMeters = midpoint.distanceTo(secondRay.origin),
                baselineMeters = baselineMeters,
                parallaxAngleDegrees = parallaxAngleDegrees,
                raySeparationMeters = raySeparationMeters,
            )
        }
    }
}
