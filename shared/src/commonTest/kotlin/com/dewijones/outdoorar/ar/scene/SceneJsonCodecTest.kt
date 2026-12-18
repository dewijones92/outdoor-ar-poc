package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PositiveMeters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SceneJsonCodecTest {
    @Test
    fun refinedGeoAndScaleTypesEnforceDomainBounds() {
        assertNull(Latitude.ofOrNull(91.0))
        assertNull(Latitude.ofOrNull(Double.NaN))
        assertEquals(90.0, Latitude.clamped(120.0).value, 1e-6)

        assertNull(Longitude.ofOrNull(-185.0))
        assertEquals(-180.0, Longitude.clamped(-200.0).value, 1e-6)

        assertNull(PositiveScale.ofOrNull(0f))
        assertNull(PositiveScale.ofOrNull(20f))
        assertEquals(PositiveScale.MIN, PositiveScale.clamped(-3f).value, 1e-6f)
        assertEquals(PositiveScale.MAX, PositiveScale.clamped(99f).value, 1e-6f)
    }

    @Test
    fun haversineDistanceMatchesKnownMetricSeparations() {
        val dinefwrFort = GeoOrigin(Latitude.clamped(51.8819), Longitude.clamped(-4.0108))
        val hundredMetersNorth = GeoOrigin(Latitude.clamped(51.8828), Longitude.clamped(-4.0108))

        assertEquals(0f, dinefwrFort.distanceTo(dinefwrFort).value, 1e-3f)
        val distMeters = dinefwrFort.distanceTo(hundredMetersNorth).value
        assertTrue(distMeters in 95f..105f, "Expected ~100m separation, got $distMeters m")
    }

    @Test
    fun savedSpotSurvivesTheJsonRoundTrip() {
        val scene =
            ArScene(
                id = SceneId("scene_1"),
                name = "Garden",
                origin =
                    GeoOrigin(
                        latitude = Latitude.clamped(52.1234567),
                        longitude = Longitude.clamped(-3.7654321),
                        accuracyMeters = PositiveMeters.require(4.2f),
                    ),
                sceneNorth = Degrees(-123.456f),
                calibrationHeading = Degrees(15f),
            )

        assertEquals(scene, SceneJsonCodec.parseJson(SceneJsonCodec.toJson(scene)))
    }

    @Test
    fun fileFromBeforeSpotsWereSavedLoadsAsNotAnchored() {
        val old =
            """
            {
              "id": "scene_old",
              "name": "Old Garden",
              "latitude": 51.8819000,
              "longitude": -4.0108000,
              "calibrationHeadingDeg": 12.000,
              "createdAtEpochMs": 1000,
              "updatedAtEpochMs": 2000,
              "objects": []
            }
            """.trimIndent()

        val loaded = SceneJsonCodec.parseJson(old)

        assertNull(loaded.sceneNorth)
        assertNull(loaded.anchor)
        assertEquals(12f, loaded.calibrationHeading.value, 1e-3f)
        assertEquals(51.8819, requireNotNull(loaded.origin).latitude.value, 1e-7)
    }
}
