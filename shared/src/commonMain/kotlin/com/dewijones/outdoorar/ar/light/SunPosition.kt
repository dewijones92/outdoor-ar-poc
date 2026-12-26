package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.PreciseRadians
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class SunAngles(
    val elevation: PreciseDegrees,
    val azimuth: PreciseDegrees,
)

// The sun's apparent place from Jean Meeus, Astronomical Algorithms (chapters 12, 13 and 25, low accuracy). It is right
// to about 0.01 degrees. The bending of light in the air is left out: it only matters within a degree of the horizon.
object SunPosition {
    private const val MS_PER_DAY = 86_400_000.0
    private const val EPOCH_AS_DAYS_AFTER_2000 = -10_957.5
    private const val DAYS_PER_CENTURY = 36_525.0

    fun at(
        place: GeoOrigin,
        epochMs: Double,
    ): SunAngles {
        val days = epochMs / MS_PER_DAY + EPOCH_AS_DAYS_AFTER_2000
        val centuries = days / DAYS_PER_CENTURY
        val node = radians(125.04 - 1_934.136 * centuries)
        val along = radians(apparentLongitude(centuries, node))
        val tilt = radians(23.439291 - 0.0130042 * centuries + 0.00256 * cos(node))

        val declination = asin(sin(tilt) * sin(along))
        val rightAscension = atan2(cos(tilt) * sin(along), cos(along))
        val siderealTime = radians(280.46061837 + 360.98564736629 * days + place.longitude.value)
        val hourAngle = siderealTime - rightAscension

        val latitude = place.latitude.degrees.toRadians().value
        val sineOfElevation = sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(hourAngle)
        val towardsEast = -cos(declination) * sin(hourAngle)
        val towardsNorth = sin(declination) * cos(latitude) - cos(declination) * cos(hourAngle) * sin(latitude)
        return SunAngles(
            elevation = PreciseRadians(asin(sineOfElevation.coerceIn(-1.0, 1.0))).toDegrees(),
            azimuth =
                PreciseDegrees(PreciseRadians(atan2(towardsEast, towardsNorth)).toDegrees().value.mod(FULL_TURN)),
        )
    }

    private fun apparentLongitude(
        centuries: Double,
        node: Double,
    ): Double {
        val anomaly = radians(357.52911 + centuries * (35_999.05029 - 0.0001537 * centuries))
        val centre =
            (1.914602 - centuries * (0.004817 + 0.000014 * centuries)) * sin(anomaly) +
                (0.019993 - 0.000101 * centuries) * sin(2.0 * anomaly) +
                0.000289 * sin(3.0 * anomaly)
        val mean = 280.46646 + centuries * (36_000.76983 + 0.0003032 * centuries)
        return mean + centre - 0.00569 - 0.00478 * sin(node)
    }

    private fun radians(degrees: Double): Double = PreciseDegrees(degrees.mod(FULL_TURN)).toRadians().value

    private const val FULL_TURN = 360.0
}
