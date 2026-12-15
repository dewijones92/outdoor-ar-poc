package com.dewijones.outdoorar.ar.math

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class EquirectangularUv(
    val u: Float,
    val v: Float,
)

data class AzimuthElevation(
    val azimuth: Degrees,
    val elevation: Degrees,
)

data class OffScreenBearing(
    val relativeYaw: Degrees,
    val relativePitch: Degrees,
    val isInView: Boolean,
    val screenEdgeAngle: Radians,
)

object SkyDomeMath {
    val DEFAULT_HORIZONTAL_FOV = Degrees(60f)
    val DEFAULT_VERTICAL_FOV = Degrees(75f)

    // OpenGL world convention: azimuth 0 deg = -Z forward, +90 deg = +X right, elevation +90 deg = +Y zenith.
    fun azimuthElevationToUnitSphere(
        azimuth: Degrees,
        elevation: Degrees,
    ): UnitVec3 {
        val clampedElevation = Degrees(elevation.value.coerceIn(-90f, 90f))
        val azRad = azimuth.toRadians().value
        val elRad = clampedElevation.toRadians().value
        val cosEl = cos(elRad)
        return UnitVec3.require(
            Vec3(
                x = cosEl * sin(azRad),
                y = sin(elRad),
                z = -cosEl * cos(azRad),
            ),
        )
    }

    fun unitSphereToAzimuthElevation(direction: UnitVec3): AzimuthElevation {
        val azimuth = Radians(atan2(direction.x, -direction.z)).toDegrees().normalizedSigned()
        val elevation = Radians(asin(direction.y.coerceIn(-1f, 1f))).toDegrees()
        return AzimuthElevation(azimuth = azimuth, elevation = elevation)
    }

    fun azimuthElevationToEquirectangularUv(
        azimuth: Degrees,
        elevation: Degrees,
    ): EquirectangularUv {
        val wrappedAzimuth = azimuth.normalizedSigned().value
        val clampedElevation = elevation.value.coerceIn(-90f, 90f)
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
    ): AzimuthElevation {
        val wrappedU = ((u % 1f) + 1f) % 1f
        val clampedV = v.coerceIn(0f, 1f)
        val azimuth = Degrees((wrappedU - 0.5f) * 360f).normalizedSigned()
        val elevation = Degrees((0.5f - clampedV) * 180f)
        return AzimuthElevation(azimuth = azimuth, elevation = elevation)
    }

    fun computeOffScreenBearing(
        viewerYaw: Degrees,
        viewerPitch: Degrees,
        targetAzimuth: Degrees,
        targetElevation: Degrees,
        horizontalFov: Degrees = DEFAULT_HORIZONTAL_FOV,
        verticalFov: Degrees = DEFAULT_VERTICAL_FOV,
    ): OffScreenBearing {
        val relativeYaw = (targetAzimuth - viewerYaw).normalizedSigned()
        val relativePitch = Degrees((targetElevation - viewerPitch).value.coerceIn(-180f, 180f))
        val isInView =
            relativeYaw.abs() <= horizontalFov * 0.5f &&
                relativePitch.abs() <= verticalFov * 0.5f
        val screenEdgeAngle = Radians(atan2(relativePitch.value, relativeYaw.value))
        return OffScreenBearing(
            relativeYaw = relativeYaw,
            relativePitch = relativePitch,
            isInView = isInView,
            screenEdgeAngle = screenEdgeAngle,
        )
    }
}
