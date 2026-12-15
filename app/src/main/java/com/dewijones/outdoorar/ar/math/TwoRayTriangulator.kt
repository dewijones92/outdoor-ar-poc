package com.dewijones.outdoorar.ar.math

import kotlin.math.acos

data class CameraRay(
    val origin: Vec3,
    val direction: UnitVec3,
)

sealed interface TriangulationResult {
    data class Success(
        val point: Vec3,
        val distanceFromSecondCamera: Meters,
        val baseline: Meters,
        val parallaxAngle: Degrees,
        val raySeparation: Meters,
    ) : TriangulationResult

    data class InsufficientParallax(
        val baseline: Meters,
        val parallaxAngle: Degrees,
    ) : TriangulationResult

    data class DivergingRays(
        val t1: Float,
        val t2: Float,
    ) : TriangulationResult
}

object TwoRayTriangulator {
    private const val DENOM_EPSILON = 1e-6f

    val DEFAULT_MIN_BASELINE = PositiveMeters.require(0.25f)
    val DEFAULT_MIN_PARALLAX = Degrees(1.5f)
    val DEFAULT_MAX_RAY_SEPARATION = PositiveMeters.require(2.0f)

    fun triangulate(
        firstRay: CameraRay,
        secondRay: CameraRay,
        minBaseline: PositiveMeters = DEFAULT_MIN_BASELINE,
        minParallax: Degrees = DEFAULT_MIN_PARALLAX,
        maxRaySeparation: PositiveMeters = DEFAULT_MAX_RAY_SEPARATION,
    ): TriangulationResult {
        val d1 = firstRay.direction
        val d2 = secondRay.direction
        val baseline = firstRay.origin.distanceMetersTo(secondRay.origin)

        val cosAngle = d1.dot(d2).coerceIn(-1f, 1f)
        val parallaxAngle = Radians(acos(cosAngle)).toDegrees()
        val denom = 1f - cosAngle * cosAngle

        if (baseline < minBaseline.toMeters() || parallaxAngle < minParallax || denom <= DENOM_EPSILON) {
            return TriangulationResult.InsufficientParallax(
                baseline = baseline,
                parallaxAngle = parallaxAngle,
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
        val raySeparation = pointOnFirst.distanceMetersTo(pointOnSecond)

        return if (raySeparation > maxRaySeparation.toMeters()) {
            TriangulationResult.DivergingRays(t1 = t1, t2 = t2)
        } else {
            val midpoint = (pointOnFirst + pointOnSecond) * 0.5f
            TriangulationResult.Success(
                point = midpoint,
                distanceFromSecondCamera = midpoint.distanceMetersTo(secondRay.origin),
                baseline = baseline,
                parallaxAngle = parallaxAngle,
                raySeparation = raySeparation,
            )
        }
    }
}
