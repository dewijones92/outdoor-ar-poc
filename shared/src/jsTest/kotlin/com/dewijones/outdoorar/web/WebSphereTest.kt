package com.dewijones.outdoorar.web

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebSphereTest {
    @Test
    fun theCatalogGivesTheShellEverythingItDraws() {
        assertEquals(
            listOf("roman_fort_sphere.png", "sample_garden_sphere.png"),
            builtInSpheres().map { it.fileName },
        )
        assertEquals(listOf("Roman fort"), builtInSpheres().filter { it.isOfferedFirst }.map { it.name })
        val mesh = WebSphereMesh()
        assertEquals(33 * 65 * mesh.strideBytes / Float.SIZE_BYTES, mesh.vertices.size)
        assertEquals(32 * 64 * 6, mesh.indices.size)
        assertTrue(WebSphereShaders().vertex.startsWith("#version 300 es"))
        assertTrue(WebSphereShaders().fragment.startsWith("#version 300 es"))
        val labels = sphereLabels()
        assertEquals(labels.size, labels.map { it.id }.toSet().size)
        assertTrue(labels.all { it.text.isNotBlank() })
        val size = assertNotNull(sphereTextureSize(8_192, 4_096, 16_384))
        assertEquals(4_096 to 2_048, size.width to size.height)
        assertNull(sphereTextureSize(0, 4_096, 16_384))
    }

    @Test
    fun aPictureOpensInTheMiddleOfTheScreen() {
        val engine = upright()
        val sphere = WebSphere(engine)
        assertNull(sphere.draw())
        engine.turnRightTo(40.0)

        sphere.showFile()

        assertOnTheMiddleOfTheScreen(sphere, x = 0f, z = -1f)
        assertTrue(sphere.view().controlsOpen)
        assertEquals("85%", sphere.view().opacityText)
    }

    @Test
    fun turningThePhoneShowsAnotherPartAndPutTheMiddleHereBringsItBack() {
        val engine = upright()
        val sphere = WebSphere(engine)
        sphere.showFile()
        engine.turnRightTo(90.0)
        assertOnTheMiddleOfTheScreen(sphere, x = 1f, z = 0f)

        sphere.putMiddleHere()

        assertOnTheMiddleOfTheScreen(sphere, x = 0f, z = -1f)
        assertEquals("", sphere.view().hint)
        sphere.directionLost()
        assertTrue(sphere.view().hint.contains("Put the middle here"))
    }

    @Test
    fun thePictureUsesThePoseTheObjectsWereDrawnWith() {
        val engine = upright()
        val sphere = WebSphere(engine)
        sphere.showFile()
        engine.pictureStarted(1_080, 1_920)
        engine.pictureShown(1_080, 1_920, 1_000.0, 1_050.0)

        engine.updateOrientationEuler(270.0, 90.0, 0.0, 0, 1_060.0)
        engine.draws(1_060.0)

        assertOnTheMiddleOfTheScreen(sphere, x = 0f, z = -1f)
    }

    @Test
    fun draggingTheViewMovesThePictureToo() {
        val engine = upright()
        val sphere = WebSphere(engine)
        sphere.showFile()
        val before = assertNotNull(sphere.draw()).mvpMatrix

        engine.dragSideways(100.0, 0.0)

        val after = assertNotNull(sphere.draw()).mvpMatrix
        assertTrue(before.indices.any { abs(before[it] - after[it]) > 0.01f })
    }

    @Test
    fun removingSaysWhetherTheStoredCopyHasToGo() {
        val sphere = WebSphere(upright())
        val garden = sphere.openBuiltIn("garden-sample")
        assertNotNull(sphere.measured(garden, 2_048, 1_024, 4_096))
        sphere.opened(garden)
        assertFalse(sphere.remove())
        assertNull(sphere.draw())

        sphere.showFile()
        assertTrue(sphere.remove())
        assertNull(sphere.draw())
        assertFalse(sphere.openControls())
        assertEquals(0, sphere.openBuiltIn("no-such-picture"))
    }

    @Test
    fun theViewSaysWhenAPictureIsOnItsWay() {
        val sphere = WebSphere(upright())
        assertTrue(sphere.view().isOff)
        assertFalse(sphere.view().isOpening)

        val fort = sphere.openBuiltIn("roman-fort")

        assertTrue(sphere.view().isOpening)
        assertFalse(sphere.view().isOff)
        sphere.failed(fort, "not-fetched")
        assertFalse(sphere.view().isOpening)
        assertTrue(sphere.view().message.orEmpty().contains("couldn't be fetched"))
    }

    @Test
    fun badPicturesGetAMessageAndNoTexture() {
        val sphere = WebSphere(upright())

        val photo = sphere.openFile(1_000.0)
        assertNull(sphere.measured(photo, 4_032, 3_024, 4_096))
        assertTrue(sphere.view().message.orEmpty().contains("4032 by 3024"))
        assertEquals(0, sphere.openFile(900_000_000.0))
        assertTrue(sphere.view().message.orEmpty().contains("too big"))
        val broken = sphere.openFile(1_000.0)
        assertTrue(sphere.isOpening(broken))
        sphere.failed(broken, "unreadable")
        assertFalse(sphere.isOpening(broken))
        assertTrue(sphere.view().message.orEmpty().contains("couldn't be opened"))
    }

    @Test
    fun anInvisiblePictureIsNotDrawn() {
        val sphere = WebSphere(upright())
        sphere.showFile()

        sphere.setOpacityPercent(0)
        assertNull(sphere.draw())
        sphere.setOpacityPercent(50)
        assertEquals(0.5f, assertNotNull(sphere.draw()).opacity)
    }

    private fun upright(): WebEngine {
        val engine = WebEngine()
        engine.resize(1_080, 2_400)
        engine.resume()
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 1_000.0)
        return engine
    }

    private fun WebEngine.turnRightTo(degrees: Double) {
        updateOrientationEuler(360.0 - degrees, 90.0, 0.0, 0, 2_000.0)
        draws(2_000.0)
    }

    private fun WebSphere.showFile() {
        val request = openFile(1_000.0)
        assertNotNull(measured(request, 2_048, 1_024, 4_096))
        opened(request)
    }

    private fun assertOnTheMiddleOfTheScreen(
        sphere: WebSphere,
        x: Float,
        z: Float,
    ) {
        val mvp = assertNotNull(sphere.draw()).mvpMatrix
        val w = mvp[3] * x + mvp[11] * z + mvp[15]
        assertTrue(w > 0f, "($x, $z) is behind the phone")
        val offCentre = hypot((mvp[0] * x + mvp[8] * z + mvp[12]) / w, (mvp[1] * x + mvp[9] * z + mvp[13]) / w)
        assertTrue(offCentre < 1e-3f, "($x, $z) is $offCentre away from the middle of the screen")
    }
}
