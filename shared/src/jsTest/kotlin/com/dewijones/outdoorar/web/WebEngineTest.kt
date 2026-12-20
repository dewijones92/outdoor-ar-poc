package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.SceneJsonCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebEngineTest {
    @Test
    fun theCatalogExposesEveryCapabilityAssetAndMesh() {
        assertEquals(7, capabilityTexts().size)
        assertEquals("walk-around-ar", capabilityTexts().last().id)

        val assets = assetCatalog()
        assertEquals(30, assets.size)
        assets.forEach { asset ->
            val mesh = assertNotNull(meshFor(asset.id), "No mesh for ${asset.id}")
            assertTrue(mesh.vertexCount > 0)
            assertEquals(mesh.vertexCount * 3, mesh.positions.size)
            assertEquals(mesh.vertexCount * 3, mesh.normals.size)
            assertEquals(mesh.vertexCount * 3, mesh.colors.size)
        }
        assertNotNull(meshFor("SELECTION_RING"))
        assertNull(meshFor("TELEPORTER"))
        assertTrue(WebShaders().vertex.startsWith("#version 300 es"))
        assertTrue(WebShaders().fragment.startsWith("#version 300 es"))
    }

    @Test
    fun aNewSceneIsSavedToTheSpotTheSurveyMeasures() {
        val engine = WebEngine()
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        val created = engine.createScene("Garden", NOW)
        val surveyId = engine.surveyId()
        assertTrue(surveyId > 0)
        assertEquals(created.id, engine.activeSceneFile()?.id)

        assertEquals(false, engine.surveyFix(surveyId, 52.0, -4.0, Double.NaN, 4.0, 0.0, 0.0))
        assertEquals(false, engine.surveyFix(surveyId, 52.0, -4.0, Double.NaN, 4.0, 1_000.0, 1_000.0))

        var complete = false
        var index = 0
        while (!complete && index < 400) {
            val timestampMs = 1_000.0 + index * 20.0
            engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, timestampMs)
            complete = engine.surveyCompassHeading(surveyId, 40.0, 90.0, 0.0, 0, timestampMs, 5.0)
            index++
        }
        assertTrue(complete, "The survey never completed")

        engine.finishSurvey(surveyId, NOW + 5_000.0)

        assertEquals(0, engine.surveyId())
        assertTrue(engine.view().status.orEmpty().startsWith("Spot saved."), "Status was ${engine.view().status}")
        val saved = SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json)
        assertNotNull(saved.anchor)
        assertEquals((NOW + 5_000.0).toLong(), saved.updatedAtEpochMs)
    }

    @Test
    fun aSurveyThatCannotReadTheLocationLeavesTheSceneUnsaved() {
        val engine = WebEngine()
        engine.resume()
        engine.createScene("Garden", NOW)

        engine.failSurvey(engine.surveyId(), "PermissionMissing", NOW)

        assertEquals(0, engine.surveyId())
        assertTrue(engine.view().status.orEmpty().contains("precise location"), "Status was ${engine.view().status}")
        assertNull(SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json).anchor)
    }

    @Test
    fun aStaleSurveyCannotFinishOrFeedTheNextScenesSurvey() {
        val engine = WebEngine()
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        engine.createScene("Garden", NOW)
        val first = engine.surveyId()
        engine.createScene("Field", NOW)
        val second = engine.surveyId()
        assertTrue(second > 0 && second != first, "Expected a new survey, got $first then $second")

        engine.failSurvey(first, "PermissionMissing", NOW)
        engine.finishSurvey(first, NOW)
        assertEquals(false, engine.surveyFix(first, 52.0, -4.0, Double.NaN, 4.0, 0.0, 0.0))
        assertEquals(false, engine.surveyCompassHeading(first, 40.0, 90.0, 0.0, 0, 0.0, 5.0))

        assertEquals(second, engine.surveyId())
        assertEquals("Field", engine.view().sceneName)
        assertTrue(engine.drainLog().any { it.contains("survey $first finish ignored") })
    }

    @Test
    fun aSurveyThatTrackedButHeardNoGpsSaysNoFixNotNotTracking() {
        val engine = WebEngine()
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        engine.createScene("Garden", NOW)
        val surveyId = engine.surveyId()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 20.0)

        engine.finishSurvey(surveyId, NOW + 20_000.0)

        val status = engine.view().status.orEmpty()
        assertTrue(status.contains("no GPS position arrived"), "Status was $status")
    }

    @Test
    fun theSceneListSummaryComesFromTheSharedText() {
        val engine = WebEngine()
        val stored = SceneJsonCodec.toJson(ArScene.create(name = "Fort", nowEpochMs = 1_000L))
        engine.loadScenes(arrayOf(stored))

        assertEquals("0 obj | no spot", engine.scenes().single().summary)
        val renamed = assertNotNull(engine.renamedSceneFile(engine.scenes().single().id, " Keep ", NOW))
        assertEquals("Keep", SceneJsonCodec.parseJson(renamed.json).name)
    }

    @Test
    fun renamingTheOpenSceneKeepsEditsTheStoredCopyDoesNotHave() {
        val engine = WebEngine()
        engine.resize(1080, 2400)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        val stored = SceneJsonCodec.toJson(ArScene.create(name = "Fort", nowEpochMs = 1_000L))
        engine.loadScenes(arrayOf(stored))
        val id = engine.scenes().single().id
        assertTrue(engine.openScene(id))
        engine.startPlacing("METER_CUBE")
        engine.tap(540.0, 1800.0, NOW)
        assertEquals(1, SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json).objects.size)

        // A storage refresh makes the older stored copy the saved entry again,
        // while the open scene keeps its newer edit.
        engine.loadScenes(arrayOf(stored))

        val renamed = assertNotNull(engine.renamedSceneFile(id, "Keep", NOW))
        val renamedScene = SceneJsonCodec.parseJson(renamed.json)
        assertEquals("Keep", renamedScene.name)
        assertEquals(1, renamedScene.objects.size)
        assertEquals("Keep", engine.view().sceneName)
    }

    @Test
    fun tappingWhilePlacingAddsTheObjectInFrontOfTheCamera() {
        val engine = WebEngine()
        engine.resize(1080, 2400)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        engine.createScene("Garden", NOW)
        engine.startPlacing("METER_CUBE")
        assertEquals("place", engine.view().tool)

        engine.tap(540.0, 1800.0, NOW)

        val scene = SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json)
        val cube = scene.objects.single()
        assertTrue(cube.position.z < 0f, "The cube should be ahead, at ${cube.position}")
        assertEquals("Meter Cube", engine.view().selectedObjectName)
        val draws = engine.draws()
        assertEquals(listOf("METER_CUBE", "SELECTION_RING"), draws.map { it.meshKey })
        assertEquals(16, draws.first().mvpMatrix.size)
    }

    @Test
    fun scenesLoadFromStoredJsonAndSkipBrokenFiles() {
        val engine = WebEngine()
        val stored = SceneJsonCodec.toJson(ArScene.create(name = "Fort", nowEpochMs = 1_000L))

        assertEquals(1, engine.loadScenes(arrayOf(stored, "{ not json")))
        assertEquals(listOf("Fort"), engine.scenes().map { it.name })
        assertTrue(engine.openScene(engine.scenes().single().id))
        assertEquals("Fort", engine.view().sceneName)
    }

    private companion object {
        const val NOW = 1_700_000_000_000.0
    }
}
