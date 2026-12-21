package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude
import kotlin.test.Test
import kotlin.test.assertEquals

class MagneticDeclinationTest {
    private data class TestPoint(
        val decimalYear: Double,
        val latitude: Double,
        val longitude: Double,
        val altitudeMeters: Float,
        val expectedDeclination: Float,
    )

    // The World Magnetic Model's published test values for WMM2025 (WMM2025_TestValues.txt),
    // declination column, rounded to 0.01 degrees by the model report.
    private val officialPoints =
        listOf(
            TestPoint(2025.0, 80.0, -96.0, 48_000f, -29.91f),
            TestPoint(2025.0, 43.0, 93.0, 65_000f, 0.50f),
            TestPoint(2025.0, 0.0, 21.0, 18_000f, 1.29f),
            TestPoint(2025.0, -33.0, 109.0, 51_000f, -5.49f),
            TestPoint(2026.0, 23.0, 63.0, 69_000f, 1.17f),
            TestPoint(2027.5, -13.0, -59.0, 0f, -17.49f),
            TestPoint(2029.5, 17.0, 5.0, 33_000f, 0.89f),
        )

    @Test
    fun matchesTheModelsPublishedTestValues() {
        for (point in officialPoints) {
            val origin =
                GeoOrigin(
                    latitude = Latitude.ofOrNull(point.latitude)!!,
                    longitude = Longitude.ofOrNull(point.longitude)!!,
                    altitudeMeters = Meters(point.altitudeMeters),
                )
            assertEquals(
                point.expectedDeclination,
                MagneticDeclination.at(origin, point.decimalYear).value,
                0.02f,
                "declination at $point",
            )
        }
    }
}
