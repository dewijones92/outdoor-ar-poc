package com.dewijones.outdoorar.ar.math

import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LensCalibrationTest {
    private val viewport = PixelSize(1080, 2400)
    private val picture = PixelSize(1080, 1920)

    @Test
    fun twoTapsOnTheSameThingGiveTheRealAngle() {
        listOf(52f, 62f, 66f, 78f).forEach { realAngle ->
            val solution = LensSolver.solve(sighted(0f, realAngle), sighted(14f, realAngle))

            assertEquals(realAngle, assertIs<LensSolution.Measured>(solution).fov.angle.value, 0.2f)
        }
    }

    @Test
    fun turningTheOtherWayWorksToo() {
        val solution = LensSolver.solve(sighted(0f, 62f), sighted(-14f, 62f))

        assertEquals(62f, assertIs<LensSolution.Measured>(solution).fov.angle.value, 0.2f)
    }

    @Test
    fun aTurnThatIsTooSmallIsRefused() {
        val solution = LensSolver.solve(sighted(0f, 62f), sighted(5f, 62f))

        assertEquals(LensSolution.Refused(LensProblem.TURN_TOO_SMALL), solution)
    }

    @Test
    fun tapsOnDifferentThingsAreRefused() {
        val sameSpotAfterATurn = sighted(0f, 62f).copy(orientation = turned(14f))

        val solution = LensSolver.solve(sighted(0f, 62f), sameSpotAfterATurn)

        assertEquals(LensSolution.Refused(LensProblem.TAPS_DO_NOT_FIT), solution)
    }

    @Test
    fun anAngleNoPhoneHasIsRefused() {
        val solution = LensSolver.solve(sighted(0f, 34f), sighted(14f, 34f))

        assertEquals(LensSolution.Refused(LensProblem.TAPS_DO_NOT_FIT), solution)
    }

    @Test
    fun theSetupAsksForTwoTapsAndThenIsDone() {
        val start = LensSetup.AwaitingFirstTap()
        assertTrue(start.isActive)
        assertEquals(LensSetup.FIRST_TAP, start.prompt)

        val second = start.tapped(sighted(0f, 62f))
        assertTrue(second.isActive)
        assertEquals(LensSetup.SECOND_TAP, second.prompt)

        val done = second.tapped(sighted(14f, 62f))
        assertIs<LensSetup.Done>(done)
        assertTrue(!done.isActive)
        assertNull(done.prompt)
    }

    @Test
    fun aSmallTurnKeepsTheFirstTapAndSaysWhy() {
        val second = LensSetup.AwaitingFirstTap().tapped(sighted(0f, 62f))

        val again = second.tapped(sighted(5f, 62f))

        assertIs<LensSetup.AwaitingSecondTap>(again)
        assertTrue(again.prompt.contains("too small a turn"), again.prompt)
        assertIs<LensSetup.Done>(again.tapped(sighted(14f, 62f)))
    }

    @Test
    fun tapsThatDoNotFitStartAgainAndSayNothingWasChanged() {
        val second = LensSetup.AwaitingFirstTap().tapped(sighted(0f, 62f))

        val again = second.tapped(sighted(0f, 62f).copy(orientation = turned(14f)))

        assertIs<LensSetup.AwaitingFirstTap>(again)
        assertTrue(again.prompt.contains("nothing was changed"), again.prompt)
    }

    private fun turned(clockwise: Float): DisplayAlignedRotation =
        SensorTraceCodec.yawPitchToAlignedRotation(Degrees(clockwise), Degrees.ZERO)

    // Something straight ahead at the start moves left by focal * tan(turn) when the phone turns right.
    private fun sighted(
        turnedClockwise: Float,
        realAngle: Float,
    ): SightedPoint {
        val focal = PictureLens.focalPx(Degrees(realAngle), picture, viewport)
        val shift = focal * tan(Degrees(turnedClockwise).toRadians().value)
        return SightedPoint(
            orientation = turned(turnedClockwise),
            point = ViewportPoint(viewport.width / 2f - shift, viewport.height / 2f, viewport.width, viewport.height),
            picture = picture,
        )
    }
}
