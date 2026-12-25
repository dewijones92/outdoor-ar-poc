package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.PixelSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SpherePictureRulesTest {
    @Test
    fun aPictureTwiceAsWideAsHighIsUsedAsItIs() {
        assertEquals(
            FittedSpherePicture(PixelSize(2_048, 1_024), SpherePictureShape.TWICE_AS_WIDE),
            usable(2_048, 1_024),
        )
        assertEquals(PixelSize(4_096, 2_048), usable(4_096, 2_048).size)
        assertEquals(PixelSize(64, 32), usable(64, 32).size)
    }

    @Test
    fun aPictureThatIsNearlyTwiceAsWideIsShownWithAWarning() {
        assertEquals(SpherePictureShape.NEARLY_TWICE_AS_WIDE, usable(2_000, 970).shape)
        assertEquals(SpherePictureShape.NEARLY_TWICE_AS_WIDE, usable(2_000, 1_040).shape)
        assertEquals(SpherePictureShape.TWICE_AS_WIDE, usable(2_000, 1_003).shape)
    }

    @Test
    fun ordinaryPhotosAndPhonePanoramasAreRefused() {
        listOf(PixelSize(4_032, 3_024), PixelSize(1_920, 1_080), PixelSize(12_000, 3_000), PixelSize(1_024, 2_048))
            .forEach { size -> assertEquals(SpherePictureProblem.WrongShape(size), refused(size)) }
    }

    @Test
    fun aPictureIsShrunkToWhatTheGraphicsCanHold() {
        assertEquals(PixelSize(4_096, 2_048), usable(8_192, 4_096).size)
        assertEquals(PixelSize(4_096, 2_048), usable(5_376, 2_688, deviceMaxSide = 16_384).size)
        assertEquals(PixelSize(2_048, 1_024), usable(5_376, 2_688, deviceMaxSide = 2_048).size)
        assertEquals(PixelSize(1, 1), SpherePictureRules.fitted(PixelSize(4_096, 2_048), deviceMaxSide = 0))
    }

    @Test
    fun aPictureThatWouldFillAPhonesMemoryIsRefused() {
        assertIs<SpherePictureProblem.TooBig>(refused(PixelSize(11_968, 5_984)))
        assertIs<SpherePictureProblem.TooBig>(refused(PixelSize(8_194, 4_097)))
        assertNull(SpherePictureRules.fileProblem(12_000_000.0))
        assertNull(SpherePictureRules.fileProblem(SpherePictureRules.MAX_FILE_BYTES))
        assertNotNull(SpherePictureRules.fileProblem(SpherePictureRules.MAX_FILE_BYTES + 1.0))
    }

    @Test
    fun aFileWithoutASizeIsNotAPicture() {
        assertIs<SpherePictureProblem.Unreadable>(refused(null))
    }

    private fun usable(
        width: Int,
        height: Int,
        deviceMaxSide: Int = 8_192,
    ): FittedSpherePicture {
        val verdict = SpherePictureRules.judge(PixelSize(width, height), deviceMaxSide)
        return assertIs<SpherePictureVerdict.Usable>(verdict).picture
    }

    private fun refused(size: PixelSize?): SpherePictureProblem =
        assertIs<SpherePictureVerdict.Refused>(SpherePictureRules.judge(size, deviceMaxSide = 8_192)).problem
}
