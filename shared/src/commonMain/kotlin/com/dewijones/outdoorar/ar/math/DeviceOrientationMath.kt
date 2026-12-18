package com.dewijones.outdoorar.ar.math

import kotlin.math.cos
import kotlin.math.sin

object DeviceOrientationMath {
    private const val FULL_TURN_DEGREES = 360.0

    fun fromEulerDegrees(
        alpha: Double,
        beta: Double,
        gamma: Double,
    ): SensorWorldRotation {
        val halfX = PreciseDegrees(beta).toRadians().value / 2.0
        val halfY = PreciseDegrees(gamma).toRadians().value / 2.0
        val halfZ = PreciseDegrees(alpha).toRadians().value / 2.0
        val cX = cos(halfX)
        val cY = cos(halfY)
        val cZ = cos(halfZ)
        val sX = sin(halfX)
        val sY = sin(halfY)
        val sZ = sin(halfZ)
        return SensorWorldRotation(
            UnitQuaternion.fromNormalizedOrIdentity(
                x = (sX * cY * cZ - cX * sY * sZ).toFloat(),
                y = (cX * sY * cZ + sX * cY * sZ).toFloat(),
                z = (cX * cY * sZ + sX * sY * cZ).toFloat(),
                w = (cX * cY * cZ - sX * sY * sZ).toFloat(),
            ),
        )
    }

    fun fromCompassHeadingDegrees(
        magneticHeading: Double,
        beta: Double,
        gamma: Double,
    ): SensorWorldRotation = fromEulerDegrees(FULL_TURN_DEGREES - magneticHeading, beta, gamma)
}
