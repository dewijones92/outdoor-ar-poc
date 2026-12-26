package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import com.dewijones.outdoorar.ar.scene.SceneJsonCodec
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val webXrOffer =
    WebWalkOffer(
        hasWebXrAr = true,
        isApplePhone = false,
        hasCamera = true,
        hasMotionSensors = true,
        hasWebGl2 = true,
        hasWasmSimd = true,
        remembered = null,
    )

class WebWalkTest {
    private val engine =
        WebEngine().apply {
            resize(ViewportFixture.WIDTH_PX, ViewportFixture.HEIGHT_PX)
            resume()
        }
    private val walk = WebWalk(engine)
    private var nowMs = 1_000.0

    @Test
    fun nothingIsPlacedUntilTheGroundIsFoundAndTheReasonIsShown() {
        engine.createScene("Garden", NOW)
        start()
        engine.startPlacing("METER_CUBE")

        assertEquals("no-ground", engine.tap(MIDDLE_X, LOW_Y, NOW))
        assertTrue(walk.view().message.orEmpty().startsWith("Nothing was placed"), "${walk.view().message}")
        assertEquals(0, objects().size)

        findGround()

        assertEquals("walking", walk.view().phase)
        assertEquals("placed", engine.tap(MIDDLE_X, LOW_Y, NOW))
        assertEquals(-1.2f, objects().single().y, 1e-3f)
    }

    @Test
    fun skyObjectsNeedNoGround() {
        engine.createScene("Garden", NOW)
        start()
        engine.startPlacing("BIRD")

        assertEquals("placed", engine.tap(MIDDLE_X, 600.0, NOW))
    }

    @Test
    fun aStepToTheRightMovesNearObjectsLeftButNotThe360Picture() {
        placeACubeWhileWalking()
        val sphere = WebSphere(engine)
        val request = sphere.openFile(nowMs)
        assertNotNull(sphere.measured(request, 2_048, 1_024, 4_096))
        sphere.opened(request)
        frame()
        val cube = cubeOnScreen()
        val picture = assertNotNull(sphere.draw()).mvpMatrix

        frame(x = 1.0)

        assertEquals(0f, cube, 0.01f)
        assertTrue(cubeOnScreen() < -0.3f, "The cube is at ${cubeOnScreen()}")
        val after = assertNotNull(sphere.draw()).mvpMatrix
        assertTrue(picture.indices.all { abs(picture[it] - after[it]) < 1e-4f }, "The picture moved")
    }

    @Test
    fun tappingAnObjectWorksFromWhereThePersonStandsNow() {
        placeACubeWhileWalking()
        engine.clearSelection()
        frame(x = 1.4)

        assertEquals("none", engine.tap(MIDDLE_X, LOW_Y, NOW))
        val left = MIDDLE_X * (1.0 + cubeOnScreen())
        assertEquals("selected", engine.tap(left, LOW_Y, NOW))
    }

    @Test
    fun theSceneKeepsItsDirectionThroughAWalkEvenWhenItWasTurnedByHand() {
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)
        engine.createScene("Garden", NOW)
        engine.startPlacing("METER_CUBE")
        engine.tap(MIDDLE_X, LOW_Y, NOW)
        engine.clearSelection()
        engine.dragSideways(-60.0, NOW)
        engine.draws(nowMs)
        val before = cubeOnScreen()
        assertTrue(abs(before) > 0.05f, "The drag should have turned the view, cube at $before")

        start()
        assertEquals(before, cubeOnScreen(), 0.02f)
        engine.dragSideways(-60.0, NOW)
        frame()
        assertEquals(before, cubeOnScreen(), 0.02f)

        walk.requestStop()
        walk.ended()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)
        engine.draws(nowMs)
        assertEquals(before, cubeOnScreen(), 0.02f)
        assertTrue(walk.view().isOff)
        assertNull(walk.view().message)
    }

    @Test
    fun hidingTheAppWhileWalkingKeepsAnUnsavedSceneAroundThePerson() {
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)
        engine.createScene("Garden", NOW)
        start()
        findGround()
        frame(z = -8.0)
        engine.startPlacing("METER_CUBE")
        assertEquals("placed", engine.tap(MIDDLE_X, LOW_Y, NOW))
        val whileWalking = cubeDistance()

        walk.interrupted()
        engine.pause()
        frame(z = -8.0)
        walk.ended()
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)

        assertEquals(whileWalking, cubeDistance(), 0.02f)
        assertTrue(walk.view().message.orEmpty().startsWith("Walk-around AR has stopped"), "${walk.view().message}")
        engine.pause()
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)
        assertEquals(whileWalking, cubeDistance(), 0.02f)
        assertTrue(walk.requestStart(webXrOffer))
    }

    @Test
    fun aRefusalGivesAMessageAndAllowsAnotherTry() {
        assertTrue(walk.requestStart(webXrOffer))
        assertFalse(walk.requestStart(webXrOffer), "A double tap must not start twice")

        walk.failed("NotSupportedError")

        assertTrue(walk.view().isOff)
        assertTrue(walk.view().message.orEmpty().contains("Google Play Services for AR"))
        walk.messageSeen()
        assertNull(walk.view().message)
        assertTrue(walk.requestStart(webXrOffer))
    }

    @Test
    fun aSurveyWhileWalkingUsesTheWalkedPlaceAndItsOwnDirection() {
        val still = spotSavedAfterWalking(ahead = 0.0)
        val walked = spotSavedAfterWalking(ahead = 6.0)

        assertEquals(6f, walked.origin.offsetTo(still.origin).north.value, 0.1f)
        assertTrue((walked.sceneNorth - still.sceneNorth).normalizedSigned().abs() < Degrees(0.5f))
    }

    @Test
    fun aRecordingHoldsTheWalkButNoCoordinates() {
        val diagnostics = WebDiagnostics("0.1.0", "abcdef0", "2026-12-26T10:00:00Z")
        diagnostics.start(nowMs)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, nowMs)
        engine.draws(nowMs)
        diagnostics.frame(engine, nowMs)
        start()
        findGround()
        diagnostics.frame(engine, nowMs)
        val note = assertNotNull(walk.note(nowMs))
        walk.frameWithoutPose(nowMs + 16.0)
        diagnostics.frame(engine, nowMs + 16.0)

        val telemetry = assertNotNull(diagnostics.stop(nowMs + 20.0)).dataFiles().first().text

        assertTrue(note.contains("phase=walking ground_height_m=-1.40"), note)
        assertTrue(telemetry.contains("web_walk_around") && telemetry.contains("PAUSED"), telemetry)
        assertTrue(assertNotNull(walk.lastNote()).contains("phase=tracking-lost"))
        assertFalse(Regex("latitude|longitude").containsMatchIn(note))
    }

    private fun spotSavedAfterWalking(ahead: Double): GeoAnchor {
        val engine = WebEngine().apply { resume() }
        val walk = WebWalk(engine)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 1_000.0)
        walk.requestStart(webXrOffer)
        walk.frame(poseAt(), ViewportFixture.projection(), true, 1_000.0)
        val stored = SceneJsonCodec.toJson(ArScene.create(name = "Fort", nowEpochMs = 1_000L))
        engine.loadScenes(arrayOf(stored))
        engine.openScene(engine.scenes().single().id)
        engine.saveSpot()
        val surveyId = engine.surveyId()
        var complete = false
        var index = 0
        while (!complete && index < 400) {
            val atMs = 1_000.0 + index * 20.0
            walk.frame(poseAt(z = -ahead), ViewportFixture.projection(), true, atMs)
            engine.surveyFix(surveyId, 52.0, -4.0, Double.NaN, 4.0, atMs, atMs)
            complete = engine.surveyCompassHeading(surveyId, 0.0, 90.0, 0.0, 0, atMs, 5.0)
            index++
        }
        assertTrue(complete, "The survey never completed")
        engine.finishSurvey(surveyId, NOW)
        return assertNotNull(SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json).anchor)
    }

    private fun placeACubeWhileWalking() {
        engine.createScene("Garden", NOW)
        start()
        findGround()
        engine.startPlacing("METER_CUBE")
        assertEquals("placed", engine.tap(MIDDLE_X, LOW_Y, NOW))
    }

    private fun start() {
        assertTrue(walk.requestStart(webXrOffer))
        frame()
    }

    private fun findGround() {
        repeat(12) {
            frame()
            walk.groundHit(WebPose(0.0, -1.4, -1.0, 0.0, 0.0, 0.0, 1.0), nowMs)
        }
    }

    private fun frame(
        x: Double = 0.0,
        z: Double = 0.0,
    ) {
        nowMs += 50.0
        walk.frame(poseAt(x = x, z = z), ViewportFixture.projection(), true, nowMs)
    }

    private fun poseAt(
        x: Double = 0.0,
        z: Double = 0.0,
    ): WebPose = WebPose(x, 0.0, z, 0.0, 0.0, 0.0, 1.0)

    private fun objects(): List<SceneOffsetMeters> =
        SceneJsonCodec.parseJson(assertNotNull(engine.activeSceneFile()).json).objects.map { it.position }

    private fun cubeDistance(): Float = engine.draws(nowMs).first { it.meshKey == "METER_CUBE" }.mvpMatrix[15]

    private fun cubeOnScreen(): Float {
        val mvp = engine.draws(nowMs).first { it.meshKey == "METER_CUBE" }.mvpMatrix
        return mvp[12] / mvp[15]
    }

    private companion object {
        const val NOW = 1_700_000_000_000.0
        const val MIDDLE_X = ViewportFixture.WIDTH_PX / 2.0
        const val LOW_Y = 1_700.0
    }
}
