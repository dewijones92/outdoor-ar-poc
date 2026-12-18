package com.dewijones.outdoorar.ar.math

import kotlin.math.cos
import kotlin.math.sin

object DeviceOrientationMath {
    private val FULL_TURN = PreciseDegrees(360.0)

    fun fromEuler(
        alpha: PreciseDegrees,
        beta: PreciseDegrees,
        gamma: PreciseDegrees,
    ): SensorWorldRotation {
        val halfX = (beta / 2.0).toRadians().value
        val halfY = (gamma / 2.0).toRadians().value
        val halfZ = (alpha / 2.0).toRadians().value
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

    fun fromCompassHeading(
        magneticHeading: PreciseDegrees,
        beta: PreciseDegrees,
        gamma: PreciseDegrees,
    ): SensorWorldRotation = fromEuler(FULL_TURN - magneticHeading, beta, gamma)
}
