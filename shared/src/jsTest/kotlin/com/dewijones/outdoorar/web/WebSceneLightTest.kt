package com.dewijones.outdoorar.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebSceneLightTest {
    private val engine = WebEngine()
    private val light = WebSceneLight(engine)

    @Test
    fun aWarmPictureMakesTheLightWarmerAndPuttingTheCameraAwayUndoesIt() {
        val neutral = light.at(0.0)
        assertTrue(light.wantsPicture(0.0))
        light.picture(lampLight(), 0.0)
        assertEquals(1, light.drainNews().count { it.contains("source=camera") })

        val warm = after(seconds = 20)
        assertTrue(warm.sky[0] > neutral.sky[0] * 1.05f)
        assertTrue(warm.sky[2] < neutral.sky[2] * 0.95f)

        engine.pictureStopped()
        val later = after(seconds = 40)
        assertEquals(neutral.sky[0], later.sky[0], 0.005f)
        assertEquals(neutral.sky[2], later.sky[2], 0.005f)
    }

    @Test
    fun aMeasurementWithoutAllItsColoursIsLeftOut() {
        light.phoneLight(floatArrayOf(1f), floatArrayOf(1f, 1f, 1f), 0.0)

        assertEquals(0, light.drainNews().size)
    }

    @Test
    fun anObjectOnTheGroundThrowsAShadowAndABirdDoesNot() {
        engine.resize(1080, 2400)
        engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, 0.0)
        engine.createScene("Garden", 0.0)
        engine.startPlacing("BIRD")
        engine.tap(540.0, 1200.0, 0.0)
        assertEquals(listOf(false, false), engine.draws(0.0).map { it.takesShadow })
        assertNull(light.shadows())

        engine.startPlacing("METER_CUBE")
        engine.tap(540.0, 1800.0, 0.0)
        engine.draws(16.0)
        val shadows = assertNotNull(light.shadows())

        assertEquals(listOf("METER_CUBE"), shadows.casters.map { it.meshKey })
        val ground = shadows.grounds.single()
        assertEquals(1, ground.contactCount)
        assertEquals(4, ground.contactPlaces.size)
        assertEquals(3, ground.contactSizes.size)
        assertEquals(shadows.version, assertNotNull(light.shadows()).version)
    }

    @Test
    fun aMeshSaysWhereItsPaintedShadowEnds() {
        val cube = assertNotNull(meshFor("METER_CUBE"))

        assertEquals(36, cube.shadowDiscVertices)
        assertTrue((0 until 36).all { cube.positions[it * 3 + 1] < 0.01f })
        assertEquals(0, assertNotNull(meshFor("BIRD")).shadowDiscVertices)
    }

    private fun after(seconds: Int): WebLight {
        for (tick in (seconds - 20) * TICKS_PER_SECOND..seconds * TICKS_PER_SECOND) {
            light.at(tick * 1_000.0 / TICKS_PER_SECOND)
        }
        return light.at(seconds * 1_000.0)
    }

    private fun lampLight(): ByteArray {
        val colour = byteArrayOf(130.toByte(), 115, 105, 255.toByte())
        return ByteArray(160 * 90 * 4) { colour[it % 4] }
    }

    private companion object {
        const val TICKS_PER_SECOND = 10
    }
}
