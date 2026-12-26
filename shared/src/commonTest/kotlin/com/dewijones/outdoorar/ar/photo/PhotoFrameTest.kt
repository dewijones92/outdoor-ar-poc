package com.dewijones.outdoorar.ar.photo

import com.dewijones.outdoorar.ar.math.PixelSize
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoFrameTest {
    @Test
    fun aNarrowScreenShowsTheMiddleOfAnUprightPictureInItsOwnPixels() {
        val frame = PhotoFrame.of(picture = PixelSize(1080, 1920), screen = PixelSize(414, 896))

        assertEquals(PixelSize(887, 1920), frame.part)
        assertEquals(96, frame.left)
        assertEquals(0, frame.top)
        assertEquals(frame.part, frame.size)
    }

    @Test
    fun aWideScreenCutsOffTheTopAndTheBottom() {
        val frame = PhotoFrame.of(picture = PixelSize(1600, 1200), screen = PixelSize(1600, 800))

        assertEquals(PixelSize(1600, 800), frame.part)
        assertEquals(0, frame.left)
        assertEquals(200, frame.top)
    }

    @Test
    fun aVeryLargePictureIsMadeSmallerAndKeepsItsShape() {
        val frame = PhotoFrame.of(picture = PixelSize(3024, 4032), screen = PixelSize(828, 1792))
        val pixels = frame.size.width * frame.size.height

        assertEquals(4032, frame.part.height)
        assertTrue(pixels <= PhotoFrame.MOST_PIXELS)
        assertTrue(pixels > PhotoFrame.MOST_PIXELS * 0.98)
        val shape = frame.size.width.toFloat() / frame.size.height
        assertTrue(abs(shape - 828f / 1792f) < 0.002f, "its shape is $shape")
    }

    @Test
    fun aTinyPictureStillGivesAPhoto() {
        val frame = PhotoFrame.of(picture = PixelSize(1, 1), screen = PixelSize(400, 900))

        assertEquals(PixelSize(1, 1), frame.size)
        assertEquals(0, frame.left)
    }
}
