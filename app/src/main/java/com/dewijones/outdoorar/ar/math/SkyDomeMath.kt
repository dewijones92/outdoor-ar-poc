package com.dewijones.outdoorar.ar.math

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class EquirectangularUv(
    val u: Float,
    val v: Float,
)

data class OffScreenBearing(
    val relativeYawDegrees: Float,
    val relativePitchDegrees: Float,
    val isInView: Boolean,
    val screenEdgeAngleRadians: Float,
)

object SkyDomeMath {
    private const val DEG_TO_RAD = (PI / 180.0).toFloat()
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()

    // OpenGL world convention: azimuth 0 deg = -Z forward, +90 deg = +X right, elevation +90 deg = +Y zenith.
    fun azimuthElevationToUnitSphere(
        azimuthDegrees: Float,
        elevationDegrees: Float,
    ): Vec3 {
        val clampedElevation = elevationDegrees.coerceIn(-90f, 90f)
        val azRad = azimuthDegrees * DEG_TO_RAD
        val elRad = clampedElevation * DEG_TO_RAD
        val cosEl = cos(elRad)
        return Vec3(
            x = cosEl * sin(azRad),
            y = sin(elRad),
            z = -cosEl * cos(azRad),
        )
    }

    fun unitSphereToAzimuthElevation(direction: Vec3): Pair<Float, Float> {
        val unit = direction.normalized()
        if (unit == Vec3.ZERO) return 0f to 0f
        val azimuth = RotationMath.normalizeSignedAngleDegrees(atan2(unit.x, -unit.z) * RAD_TO_DEG)
        val elevation = asin(unit.y.coerceIn(-1f, 1f)) * RAD_TO_DEG
        return azimuth to elevation
    }

    fun azimuthElevationToEquirectangularUv(
        azimuthDegrees: Float,
        elevationDegrees: Float,
    ): EquirectangularUv {
        val wrappedAzimuth = RotationMath.normalizeSignedAngleDegrees(azimuthDegrees)
        val clampedElevation = elevationDegrees.coerceIn(-90f, 90f)
        // Center u = 0.5 on azimuth 0 deg so forward-facing markers never split across the 0/1 texture seam.
        val u =
            ((wrappedAzimuth / 360f) + 0.5f).let { raw ->
                when {
                    raw < 0f -> raw + 1f
                    raw > 1f -> raw - 1f
                    else -> raw
                }
            }
        val v = (0.5f - clampedElevation / 180f).coerceIn(0f, 1f)
        return EquirectangularUv(u = u, v = v)
    }

    fun equirectangularUvToAzimuthElevation(
        u: Float,
        v: Float,
    ): Pair<Float, Float> {
        val wrappedU = ((u % 1f) + 1f) % 1f
        val clampedV = v.coerceIn(0f, 1f)
        val azimuth = RotationMath.normalizeSignedAngleDegrees((wrappedU - 0.5f) * 360f)
        val elevation = (0.5f - clampedV) * 180f
        return azimuth to elevation
    }

    fun computeOffScreenBearing(
        viewerYawDegrees: Float,
        viewerPitchDegrees: Float,
        targetAzimuthDegrees: Float,
        targetElevationDegrees: Float,
        horizontalFovDegrees: Float = 60f,
        verticalFovDegrees: Float = 75f,
    ): OffScreenBearing {
        val relativeYaw = RotationMath.normalizeSignedAngleDegrees(targetAzimuthDegrees - viewerYawDegrees)
        val relativePitch = (targetElevationDegrees - viewerPitchDegrees).coerceIn(-180f, 180f)
        val isInView =
            abs(relativeYaw) <= horizontalFovDegrees * 0.5f &&
                abs(relativePitch) <= verticalFovDegrees * 0.5f
        val screenEdgeAngle = atan2(relativePitch, relativeYaw)
        return OffScreenBearing(
            relativeYawDegrees = relativeYaw,
            relativePitchDegrees = relativePitch,
            isInView = isInView,
            screenEdgeAngleRadians = screenEdgeAngle,
        )
    }
}
