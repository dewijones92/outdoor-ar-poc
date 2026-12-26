package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.walk.WalkSource
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebEighthWallTest {
    private val engine =
        WebEngine().apply {
            resize(ViewportFixture.WIDTH_PX, ViewportFixture.HEIGHT_PX)
            resume()
        }
    private val walk = WebWalk(engine)
    private val wall = WebEighthWall(engine)
    private val offer = offerOnAnIphone(remembered = "on")
    private var nowMs = 1_000.0

    @Test
    fun theSwitchIsOffAtFirstAndWalkingIsOnlyOfferedOnceItIsOn() {
        val fresh = offerOnAnIphone(remembered = null)

        assertTrue(fresh.isExperiment)
        assertFalse(fresh.mayWalk || fresh.usesEighthWall)
        assertEquals("none", fresh.sourceId)
        assertFalse(walk.requestStart(fresh))

        assertEquals("on", fresh.turn(isOn = true))
        assertTrue(fresh.mayWalk && fresh.usesEighthWall)
        assertEquals(WalkSource.EighthWall.id, fresh.sourceId)
        assertNull(fresh.turn(isOn = false))
        assertFalse(fresh.mayWalk)
    }

    @Test
    fun lookingDownAtTheGroundFindsItAndAnObjectStandsOnIt() {
        engine.createScene("Garden", NOW)
        startWalking()
        repeat(12) { frame(height = 1.5) }

        assertEquals("walking", walk.view().phase)
        assertTrue(walk.view().mayStartAgain)
        assertFalse(walk.view().mayFindGroundAgain)
        assertFalse(walk.coversThePhone)
        engine.startPlacing("METER_CUBE")
        assertEquals("placed", engine.tap(ViewportFixture.WIDTH_PX / 2.0, ViewportFixture.HEIGHT_PX / 2.0, NOW))
        val far = cubeDepth()

        frame(height = 1.5, ahead = 0.8)

        assertEquals(0.8 * sqrt(0.5), (far - cubeDepth()).toDouble(), 0.03)
    }

    @Test
    fun limitedTrackingKeepsTheLastPlaceAndSaysHowToStartAgain() {
        startWalking()
        repeat(12) { frame(height = 1.5) }

        frame(height = 9.0, status = "LIMITED")

        assertEquals("tracking-lost", walk.view().phase)
        assertTrue(walk.view().message.orEmpty().contains("Start again"), "${walk.view().message}")
        assertTrue(walk.view().mayStartAgain)
        frame(height = 1.5)
        assertEquals("walking", walk.view().phase)
    }

    @Test
    fun aFailedDownloadOffersTryAgain() {
        assertTrue(walk.requestStart(offer))
        wall.downloading(doneBytes = 1.0, allBytes = 4.0)
        assertTrue(walk.view().message.orEmpty().contains("25%"), "${walk.view().message}")

        walk.failed(wall.notDownloaded)

        assertTrue(walk.view().isOff)
        assertEquals("Try again", walk.view().startLabel)
        assertTrue(walk.requestStart(offer))
    }

    @Test
    fun aRecordingNamesTheSourceAndItsTracking() {
        startWalking()
        frame(height = 1.5, status = "LIMITED")

        val note = assertNotNull(walk.lastNote())

        assertTrue(note.contains("phase=starting source=8th-wall"), note)
        assertTrue(note.contains("tracking=NORMAL reason=UNSPECIFIED"), note)
        assertTrue(note.contains("tracking=LIMITED reason=UNSPECIFIED"), note)
    }

    private fun startWalking() {
        assertTrue(walk.requestStart(offer))
        wall.opening()
        frame(height = 1.5)
    }

    private fun frame(
        height: Double,
        ahead: Double = 0.0,
        status: String = "NORMAL",
    ) {
        nowMs += 50.0
        val lookingHalfwayDown = WebPose(0.0, height, -ahead, -HALF_SIN, 0.0, 0.0, HALF_COS)
        wall.frame(lookingHalfwayDown, ViewportFixture.projection(), status, "UNSPECIFIED", nowMs)
    }

    private fun cubeDepth(): Float = engine.draws(nowMs).first { it.meshKey == "METER_CUBE" }.mvpMatrix[15]

    private fun offerOnAnIphone(remembered: String?): WebWalkOffer =
        WebWalkOffer(
            hasWebXrAr = false,
            isApplePhone = true,
            hasCamera = true,
            hasMotionSensors = true,
            hasWebGl2 = true,
            hasWasmSimd = true,
            remembered = remembered,
        )

    private companion object {
        const val NOW = 1_700_000_000_000.0
        const val HALF_SIN = 0.3826834323650898
        const val HALF_COS = 0.9238795325112867
    }
}
