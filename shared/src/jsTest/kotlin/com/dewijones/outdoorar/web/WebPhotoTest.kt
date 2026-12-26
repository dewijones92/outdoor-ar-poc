package com.dewijones.outdoorar.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebPhotoTest {
    private val engine = WebEngine()
    private val photo = WebPhoto(engine)

    @Test
    fun aPhotoLeavesTheSelectionRingOutAndTheScreenKeepsIt() {
        placeACube()
        photo.ask(isWalking = false, hasCameraPicture = true, nowMs = 0.0)

        assertEquals(listOf("METER_CUBE" to 0f), photo.draws(0.0).map { it.meshKey to it.highlight })
        assertEquals(listOf("METER_CUBE", "SELECTION_RING"), engine.draws(0.0).map { it.meshKey })
        assertEquals("Meter Cube", engine.view().selectedObjectName)
    }

    @Test
    fun theRingIsGoneWhileTheControlsAreHiddenForAScreenshot() {
        placeACube()
        photo.ask(isWalking = true, hasCameraPicture = false, nowMs = 0.0)
        assertNotNull(photo.view().screenshotAdvice)
        assertEquals(2, engine.draws(0.0).size)

        photo.timePassed(assertNotNull(photo.view().changesAtMs))
        assertTrue(photo.view().hidesControls)
        assertEquals(1, engine.draws(16.0).size)

        photo.timePassed(assertNotNull(photo.view().changesAtMs))
        assertEquals(false, photo.view().hidesControls)
        assertNull(photo.view().changesAtMs)
        assertEquals(2, engine.draws(32.0).size)
    }

    @Test
    fun aPhotoHasTheShapeOfTheScreenAndANameWithOnlyTheDayAndTime() {
        engine.resize(414, 896)
        val frame = assertNotNull(photo.frameFor(1080, 1920))

        assertEquals(listOf(96, 0, 887, 1920), listOf(frame.left, frame.top, frame.partWidth, frame.partHeight))
        assertNull(photo.frameFor(0, 0))
        assertEquals("outdoor-ar-photo_20260102_030405.jpg", photo.fileName(1_767_323_045_000.0))
    }

    @Test
    fun aPhotoThatWasSharedSaysSo() {
        photo.ask(isWalking = false, hasCameraPicture = true, nowMs = 0.0)
        assertTrue(photo.view().isWaiting)
        photo.made()
        photo.sent("shared")
        photo.sent("teleported")

        assertTrue(photo.view().hasPhoto)
        assertEquals("Shared.", photo.view().message)
        photo.sheetClosed()
        assertEquals(false, photo.view().isSheetOpen)
        assertEquals("Photo", photoLabels().first { it.id == "take" }.text)
    }

    private fun placeACube() {
        engine.resize(1080, 2400)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        engine.createScene("Garden", 0.0)
        engine.startPlacing("METER_CUBE")
        engine.tap(540.0, 1800.0, 0.0)
    }
}
