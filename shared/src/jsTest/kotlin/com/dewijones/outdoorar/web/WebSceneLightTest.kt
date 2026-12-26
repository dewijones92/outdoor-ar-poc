package com.dewijones.outdoorar.web

import kotlin.test.Test
import kotlin.test.assertEquals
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
