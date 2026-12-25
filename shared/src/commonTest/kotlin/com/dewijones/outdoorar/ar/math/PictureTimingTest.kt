package com.dewijones.outdoorar.ar.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PictureTimingTest {
    private val timing = PictureTiming()

    @Test
    fun withoutAPictureThereIsNoDelay() {
        assertNull(timing.poseTimeMs(1_000.0))
        assertEquals("picture_delay_ms=0.0 picture_clock=none", timing.summary(1_000.0))
    }

    @Test
    fun aBrowserThatSaysNothingAboutFramesGetsTheTypicalDelay() {
        timing.pictureStarted()

        assertEquals(1_000.0 - PictureTiming.TYPICAL_DELAY_MS, timing.poseTimeMs(1_000.0))
        assertEquals("picture_delay_ms=60.0 picture_clock=untimed", timing.summary(1_000.0))
    }

    @Test
    fun aFrameThatSaysWhenItWasTakenIsBelieved() {
        timing.pictureStarted()
        timing.frameShown(capturedAtMs = 955.0, shownAtMs = 1_000.0)

        assertEquals(955.0, timing.poseTimeMs(1_000.0))
        assertEquals(955.0, timing.poseTimeMs(1_016.0))
        assertEquals("picture_delay_ms=45.0 picture_clock=measured", timing.summary(1_000.0))
    }

    @Test
    fun aFrameWithoutABelievableTimeCountsFromWhenItWasShown() {
        listOf(null, 1_010.0, 10.0).forEach { capturedAtMs ->
            timing.frameShown(capturedAtMs, shownAtMs = 1_000.0)

            assertEquals(1_000.0 - PictureTiming.TYPICAL_DELAY_MS, timing.poseTimeMs(1_008.0))
        }
        assertEquals("picture_delay_ms=68.0 picture_clock=estimated", timing.summary(1_008.0))
    }

    @Test
    fun aPictureThatStopsMovingDoesNotHoldTheObjectsBack() {
        timing.frameShown(capturedAtMs = 955.0, shownAtMs = 1_000.0)

        assertEquals(5_000.0 - PictureTiming.LONGEST_DELAY_MS, timing.poseTimeMs(5_000.0))
    }

    @Test
    fun stoppingThePictureEndsTheDelay() {
        timing.frameShown(capturedAtMs = 955.0, shownAtMs = 1_000.0)
        timing.pictureStopped()

        assertNull(timing.poseTimeMs(1_000.0))
    }
}
