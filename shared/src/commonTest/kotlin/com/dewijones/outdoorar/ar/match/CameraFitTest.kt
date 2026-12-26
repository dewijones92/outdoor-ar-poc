package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.OrientationHistory
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.math.PI
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CameraFitTest {
    private val size = PixelSize(91, 161)

    @Test
    fun aRightTurnPutsWhatIsNowInTheMiddleOnTheRightOfTheEarlierPicture() {
        val view = TurnedView(lookingRightBy(10.0), size, longSideDegrees = 60.0)

        assertTrue(view.project(45.0, 80.0))

        val focal = 80.5 / tan(30.0 * PI / 180.0)
        assertEquals(45.0 + focal * tan(10.0 * PI / 180.0), view.x, 1e-3)
        assertEquals(80.0, view.y, 1e-3)
        assertTrue(view.project(45.0, 80.0 + focal * tan(20.0 * PI / 180.0)))
        assertTrue(view.y > 80.0 + focal * tan(20.0 * PI / 180.0), "sideways things below the middle sink further")
    }

    @Test
    fun exactPointsGiveTheExactLensAndDelay() {
        val verdict = CameraFit.judge(pairs(lens = 63.0, delayMs = -15.0, yaw = Turning.stopAndGo))

        val found = assertIs<CameraVerdict.Found>(verdict)
        assertEquals(63f, found.fov.angle.value, 0.05f)
        assertEquals(-15.0, assertNotNull(found.delayMs), 0.5)
        assertEquals(1.0, found.figures.fittingShare)
    }

    @Test
    fun oneSteadyTurnLeavesTheDelayUnclear() {
        val verdict = CameraFit.judge(pairs(lens = 63.0, delayMs = 90.0, yaw = Turning.steadily))

        val found = assertIs<CameraVerdict.Found>(verdict)
        assertEquals(63f, found.fov.angle.value, 0.1f)
        assertNull(found.delayMs)
    }

    @Test
    fun pairsThatContradictEachOtherAreRefused() {
        val some = pairs(lens = 50.0, delayMs = 60.0, yaw = Turning.stopAndGo)
        val others = pairs(lens = 80.0, delayMs = 60.0, yaw = Turning.stopAndGo)
        val mixed = some.zip(others).flatMap { (one, other) -> listOf(one, other) }

        assertEquals(FitProblem.PAIRS_DISAGREE, assertIs<CameraVerdict.Refused>(CameraFit.judge(mixed)).problem)
    }

    @Test
    fun aLensOutsideTheBelievableRangeAndTooFewPairsAreRefused() {
        val tooWide = pairs(lens = 102.0, delayMs = 60.0, yaw = Turning.stopAndGo)

        assertEquals(FitProblem.OUT_OF_RANGE, assertIs<CameraVerdict.Refused>(CameraFit.judge(tooWide)).problem)
        val few = CameraFit.judge(tooWide.take(CameraFit.FEWEST_PAIRS - 1))
        assertEquals(FitProblem.NOT_ENOUGH_PAIRS, assertIs<CameraVerdict.Refused>(few).problem)
    }

    private fun pairs(
        lens: Double,
        delayMs: Double,
        yaw: (Double) -> Double,
    ): List<PictureMatch> {
        val orientations = OrientationHistory(keepNanos = 20_000_000_000L)
        for (step in 0..1_000) {
            val atMs = step * 10.0
            val orientation = DisplayAlignedRotation(lookingRightBy(yaw(atMs)))
            orientations.add(orientation, DisplayRotation.ROTATION_0, toNanos(atMs))
        }
        return (0 until PAIRS_TRIED)
            .mapNotNull { index ->
                val laterAtMs = 1_100.0 + index * 50.0
                PictureTurns.between(orientations, earlierAtMs = laterAtMs - 600.0, laterAtMs = laterAtMs)
            }.filter { it.forDelay(delayMs).angularDistanceTo(UnitQuaternion.IDENTITY).value > 6f }
            .map { PictureMatch(it, size, points(it, lens, delayMs)) }
    }

    private fun points(
        turns: PictureTurns,
        lens: Double,
        delayMs: Double,
    ): List<MatchedPoint> {
        val view = TurnedView(turns.forDelay(delayMs), size, lens)
        return PLACES.filter { (x, y) -> view.project(x, y) }.map { (x, y) ->
            view.project(x, y)
            MatchedPoint(x = x, y = y, foundX = view.x, foundY = view.y)
        }
    }

    private companion object {
        const val PAIRS_TRIED = 120
        val PLACES =
            listOf(12.0 to 20.0, 45.0 to 25.0, 78.0 to 30.0, 15.0 to 75.0, 45.0 to 80.0, 76.0 to 85.0, 30.0 to 120.0)
    }
}
