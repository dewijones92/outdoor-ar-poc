package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoFixSelectionTest {
    private val farAway = GeoFixture.fromHome(east = 40_000f, north = -90_000f)

    @Test
    fun noFixesIsReportedAsNoFix() {
        assertEquals(FixChoice.Rejected(SurveyProblem.NoFix), GeoFixSelection.choose(emptyList()))
    }

    @Test
    fun staleFixesAndFixesOfUnknownAccuracyAreIgnored() {
        val stale = fix(atSeconds = 1f, accuracy = 3f, ageMillis = 10_001L)
        val unrated = fix(atSeconds = 2f, accuracy = null)
        assertEquals(FixChoice.Rejected(SurveyProblem.NoFix), GeoFixSelection.choose(listOf(stale, unrated)))
    }

    @Test
    fun aFreshFixBeatsAMoreAccurateStaleOne() {
        val fresh = fix(atSeconds = 60f, accuracy = 12f)
        val stale = fix(atSeconds = 0f, accuracy = 3f, ageMillis = 60_000L)
        assertEquals(fresh, choose(stale, fresh).fix)
    }

    @Test
    fun aSingleGoodFixDoesNotStopTheMeasurementButIsUsedAtTheDeadline() {
        val only = fix(atSeconds = 1f, accuracy = 3f)
        assertEquals(
            FixChoice.Usable(fix = only, isConfirmed = false, isGoodEnoughToStop = false),
            GeoFixSelection.choose(listOf(only)),
        )
    }

    @Test
    fun twoAgreeingFixesStopTheMeasurementOnceTheBestIsGood() {
        val poor = fix(atSeconds = 1f, accuracy = 18f)
        val better = fix(atSeconds = 2f, accuracy = 9f)
        val good = fix(atSeconds = 3f, accuracy = 5f, position = GeoFixture.fromHome(east = 6f))

        val early = choose(poor, better)
        assertTrue(early.isConfirmed)
        assertFalse(early.isGoodEnoughToStop)

        assertEquals(
            FixChoice.Usable(fix = good, isConfirmed = true, isGoodEnoughToStop = true),
            choose(poor, better, good),
        )
    }

    @Test
    fun theNewerFixWinsATie() {
        val older = fix(atSeconds = 1f, accuracy = 4f)
        val newer = fix(atSeconds = 2f, accuracy = 4f, position = GeoFixture.fromHome(north = 3f))
        assertEquals(newer, choose(older, newer).fix)
        assertEquals(newer, choose(newer, older).fix)
    }

    @Test
    fun theSameLocationFromTwoProvidersCountsOnce() {
        val fromGps = fix(atSeconds = 1f, accuracy = 4f)
        assertFalse(choose(fromGps, fromGps.copy()).isConfirmed)

        val fromFused = fix(atSeconds = 1.2f, accuracy = 4f)
        assertFalse(choose(fromGps, fromFused).isConfirmed)

        val nextSecond = fix(atSeconds = 2f, accuracy = 4f)
        assertTrue(choose(fromGps, fromFused, nextSecond).isGoodEnoughToStop)
    }

    @Test
    fun aWrongFirstFixIsIgnoredOnceLaterFixesDisagree() {
        val wrong = fix(atSeconds = 1f, accuracy = 3f, position = farAway)
        val wrongAgain = wrong.copy()
        val second = fix(atSeconds = 2f, accuracy = 5f)
        val third = fix(atSeconds = 3f, accuracy = 5f)

        assertEquals(
            FixChoice.Usable(fix = second, isConfirmed = false, isGoodEnoughToStop = false),
            choose(wrong, wrongAgain, second),
        )
        assertEquals(
            FixChoice.Usable(fix = third, isConfirmed = true, isGoodEnoughToStop = true),
            choose(wrong, wrongAgain, second, third),
        )
    }

    @Test
    fun aLateWrongFixDoesNotOutvoteFixesThatAgree() {
        val first = fix(atSeconds = 1f, accuracy = 8f)
        val second = fix(atSeconds = 2f, accuracy = 7f)
        val wrong = fix(atSeconds = 3f, accuracy = 3f, position = farAway)
        assertEquals(second, choose(first, second, wrong).fix)
    }

    @Test
    fun aFixWorseThanTwentyFiveMetresIsRejectedWithItsAccuracy() {
        val edge = fix(atSeconds = 1f, accuracy = 25f)
        assertEquals(edge, choose(edge).fix)
        assertEquals(
            FixChoice.Rejected(SurveyProblem.PoorFix(PositiveMeters.require(26f))),
            GeoFixSelection.choose(
                listOf(fix(atSeconds = 1f, accuracy = 26f), fix(atSeconds = 2f, accuracy = 40f)),
            ),
        )
    }

    private fun choose(vararg fixes: GeoFix): FixChoice.Usable {
        val choice = GeoFixSelection.choose(fixes.toList())
        return choice as? FixChoice.Usable ?: error("Expected a usable fix but was $choice")
    }

    private fun fix(
        atSeconds: Float,
        accuracy: Float?,
        ageMillis: Long = 0L,
        position: GeoOrigin = GeoFixture.HOME,
    ): GeoFix =
        GeoFix(
            position = position.copy(accuracyMeters = accuracy?.let { PositiveMeters.require(it) }),
            cameraPosition = Vec3.ZERO,
            measuredAtMillis = (atSeconds * 1_000f).toLong(),
            ageMillis = ageMillis,
        )
}
