package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude
import kotlin.test.Test
import kotlin.test.assertEquals

// The expected angles come from NASA JPL Horizons (https://ssd.jpl.nasa.gov/horizons/), target 10 (the sun), geodetic
// sites, quantity 4 (apparent azimuth and elevation), without the bending of light in the air.
class SunPositionTest {
    private val greenwich = place(latitude = 51.4779, longitude = 0.0)
    private val sydney = place(latitude = -33.8595, longitude = 151.2045)
    private val equator = place(latitude = 0.0, longitude = 180.0)
    private val svalbard = place(latitude = 78.2, longitude = 15.6)

    @Test
    fun aNorthernWinterNoonIsLowInTheSouth() =
        assertSun(greenwich, DECEMBER_21_NOON, elevation = 15.080465, azimuth = 180.431751)

    @Test
    fun aNorthernSummerNoonIsHighInTheSouth() =
        assertSun(greenwich, JUNE_21_NOON, elevation = 61.956520, azimuth = 179.094121)

    @Test
    fun aNorthernSummerEveningIsInTheWest() =
        assertSun(greenwich, JUNE_21_NOON + 6 * HOUR, elevation = 18.415540, azimuth = 284.760782)

    @Test
    fun atNightTheSunIsBelowTheHorizon() =
        assertSun(greenwich, JUNE_21_NOON - 12 * HOUR, elevation = -15.085135, azimuth = 359.585083)

    @Test
    fun aSouthernSummerNoonIsHighInTheNorth() =
        assertSun(sydney, DECEMBER_21_NOON - 10 * HOUR, elevation = 79.470138, azimuth = 351.379861)

    @Test
    fun aSouthernWinterAfternoonIsLowInTheNorthWest() =
        assertSun(sydney, JUNE_21_NOON - 7 * HOUR, elevation = 18.054715, azimuth = 316.265558)

    @Test
    fun onTheDateLineAtTheEquatorAMorningSunIsInTheEast() =
        assertSun(equator, MARCH_20_AT_21, elevation = 43.185817, azimuth = 89.729857)

    @Test
    fun theMidnightSunStandsInTheNorth() =
        assertSun(svalbard, JUNE_21_NOON + 11 * HOUR, elevation = 11.633555, azimuth = 0.104254)

    private fun assertSun(
        place: GeoOrigin,
        epochMs: Double,
        elevation: Double,
        azimuth: Double,
    ) {
        val sun = SunPosition.at(place, epochMs)
        assertEquals(elevation, sun.elevation.value, TOLERANCE_DEGREES)
        assertEquals(azimuth, sun.azimuth.value, TOLERANCE_DEGREES)
    }

    private fun place(
        latitude: Double,
        longitude: Double,
    ): GeoOrigin = GeoOrigin(Latitude.clamped(latitude), Longitude.clamped(longitude))

    private companion object {
        const val TOLERANCE_DEGREES = 0.05
        const val HOUR = 3_600_000.0
        const val DECEMBER_21_NOON = 1_766_318_400_000.0
        const val JUNE_21_NOON = 1_750_507_200_000.0
        const val MARCH_20_AT_21 = 1_742_504_400_000.0
    }
}
