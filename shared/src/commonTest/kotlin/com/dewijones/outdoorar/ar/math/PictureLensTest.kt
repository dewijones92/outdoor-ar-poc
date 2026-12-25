package com.dewijones.outdoorar.ar.math

import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PictureLensTest {
    private val halfAngleTangent = tan(CameraLens.VERTICAL_FOV.toRadians().value / 2f)

    @Test
    fun aPortraitPixel7LooksExactlyAsItDidBefore() {
        val projection = project(picture = PixelSize(1080, 1920), viewport = PixelSize(1080, 2400))

        assertSameMatrix(CameraLens.projection(aspect = 1080f / 2400f), projection)
    }

    @Test
    fun withoutAPictureTheViewportItselfIsTheLens() {
        val projection = project(picture = null, viewport = PixelSize(1080, 2400))

        assertSameMatrix(CameraLens.projection(aspect = 1080f / 2400f), projection)
    }

    @Test
    fun inLandscapeTheAngleRunsAlongTheWidth() {
        val projection = project(picture = PixelSize(1920, 1080), viewport = PixelSize(2400, 1080))

        assertEquals(1f / halfAngleTangent, projection[0], TOLERANCE)
        assertEquals(1f / (halfAngleTangent * 1080f / 2400f), projection[5], TOLERANCE)
    }

    @Test
    fun aPictureThatLosesItsSidesKeepsItsFullHeight() {
        val projection = project(picture = PixelSize(1080, 1920), viewport = PixelSize(900, 1920))

        assertEquals(1f / halfAngleTangent, projection[5], TOLERANCE)
    }

    @Test
    fun aPictureThatLosesItsTopAndBottomShowsLessThanItsFullAngle() {
        val projection = project(picture = PixelSize(1080, 1920), viewport = PixelSize(1080, 960))

        assertEquals(1f / (halfAngleTangent / 2f), projection[5], TOLERANCE)
    }

    @Test
    fun aLandscapePictureInAPortraitViewportKeepsOnlyItsMiddle() {
        val projection = project(picture = PixelSize(1920, 1080), viewport = PixelSize(1080, 1920))

        assertEquals(1f / (halfAngleTangent * 1080f / 1920f), projection[5], TOLERANCE)
    }

    @Test
    fun onlyBelievableAnglesAndSizesAreAccepted() {
        assertNotNull(LongSideFov.ofOrNull(Degrees(40f)))
        assertNotNull(LongSideFov.ofOrNull(Degrees(100f)))
        assertNull(LongSideFov.ofOrNull(Degrees(39.9f)))
        assertNull(LongSideFov.ofOrNull(Degrees(100.1f)))
        assertNull(LongSideFov.ofOrNull(Degrees(Float.NaN)))
        assertNull(PixelSize.ofOrNull(0, 1080))
        assertEquals(PixelSize(1920, 1080), PixelSize.ofOrNull(1920, 1080))
    }

    private fun project(
        picture: PixelSize?,
        viewport: PixelSize,
    ): FloatArray = PictureLens.projection(LongSideFov.PIXEL_7, picture, viewport)

    private fun assertSameMatrix(
        expected: FloatArray,
        actual: FloatArray,
    ) {
        expected.indices.forEach { index -> assertEquals(expected[index], actual[index], TOLERANCE, "At $index") }
    }

    private companion object {
        const val TOLERANCE = 1e-3f
    }
}
