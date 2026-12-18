package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SceneRepositoryCodecTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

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
        assertTrue("Expected ~100m separation, got $distMeters m", distMeters in 95f..105f)
    }

    @Test
    fun repositorySupportsFullCrudAndJsonRoundTrip() {
        val repo = SceneRepository(tempFolder.newFolder("scenes"))
        val origin =
            GeoOrigin(
                latitude = Latitude.clamped(51.8819),
                longitude = Longitude.clamped(-4.0108),
                altitudeMeters = Meters(45.5f),
                accuracyMeters = PositiveMeters.require(4.2f),
            )

        val created = repo.create(name = "Dinefwr North Gate", origin = origin, nowEpochMs = 1_000L)
        assertEquals(1, repo.listAll().size)

        val cat =
            PlacedObject(
                id = PlacedObjectId("obj_cat1"),
                assetId = AssetId.CAT,
                position = SceneOffsetMeters(1.2f, 2.4f, -8.5f),
                yaw = Degrees(35f),
                scale = PositiveScale.clamped(1.4f),
                anchorKind = AnchorKind.GROUND_6DOF,
            )
        val tower =
            PlacedObject(
                id = PlacedObjectId("obj_tower1"),
                assetId = AssetId.WATCHTOWER,
                position = SceneOffsetMeters(-4.0f, 0f, -12.0f),
                yaw = Degrees(-20f),
                scale = PositiveScale.clamped(2.0f),
                anchorKind = AnchorKind.GROUND_6DOF,
            )
        val updated =
            created.copy(
                calibrationHeading = Degrees(14.5f),
                updatedAtEpochMs = 2_000L,
                objects = listOf(cat, tower),
            )
        repo.save(updated)

        val loaded = repo.load(created.id)
        assertNotNull(loaded)
        assertEquals("Dinefwr North Gate", loaded!!.name)
        assertEquals(14.5f, loaded.calibrationHeading.value, 1e-2f)
        assertEquals(2, loaded.objects.size)
        assertEquals(AssetId.CAT, loaded.objects[0].assetId)
        assertEquals(2.4f, loaded.objects[0].position.y, 1e-3f)
        assertEquals(AssetId.WATCHTOWER, loaded.objects[1].assetId)

        val renamed = repo.rename(created.id, "Back Garden Fort", nowEpochMs = 3_000L)
        assertEquals("Back Garden Fort", renamed?.name)

        val duplicated = repo.duplicate(created.id, nowEpochMs = 4_000L)
        assertNotNull(duplicated)
        assertEquals("Back Garden Fort Copy", duplicated!!.name)
        assertEquals(2, duplicated.objects.size)
        assertEquals(2, repo.listAll().size)

        val exportedJson = repo.exportJson(created.id)
        assertNotNull(exportedJson)
        val reparsed = SceneJsonCodec.parseJson(exportedJson!!)
        assertEquals(renamed!!.name, reparsed.name)
        assertEquals(2, reparsed.objects.size)

        assertTrue(repo.delete(created.id))
        assertNull(repo.load(created.id))
        assertFalse(repo.delete(created.id))
        assertEquals(1, repo.listAll().size)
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

    @Test
    fun sceneWithoutAPositionIsSavedWithoutCoordinates() {
        val created = SceneRepository(tempFolder.newFolder("no_spot")).create(name = "Garden", nowEpochMs = 1_000L)
        val json = SceneJsonCodec.toJson(created)

        assertFalse(json.contains("latitude"))
        assertFalse(json.contains("sceneNorthDeg"))
        assertNull(SceneJsonCodec.parseJson(json).origin)
        assertNull(SceneJsonCodec.parseJson(json).anchor)
    }
}
