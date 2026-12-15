package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Test

class GeoFixSelectionTest {
    @Test
    fun noFixesIsReportedAsNoFix() {
        assertEquals(FixChoice.Rejected(SurveyProblem.NoFix), GeoFixSelection.choose(emptyList()))
    }

    @Test
    fun staleFixesAndFixesOfUnknownAccuracyAreIgnored() {
        val fixes = listOf(fix(accuracy = 3f, ageMillis = 10_001L), fix(accuracy = null))
        assertEquals(FixChoice.Rejected(SurveyProblem.NoFix), GeoFixSelection.choose(fixes))
    }

    @Test
    fun aFreshFixBeatsAMoreAccurateStaleOne() {
        val fresh = fix(accuracy = 12f, ageMillis = 500L)
        val choice = GeoFixSelection.choose(listOf(fix(accuracy = 3f, ageMillis = 60_000L), fresh))
        assertEquals(FixChoice.Usable(fix = fresh, isGoodEnoughToStop = false), choice)
    }

    @Test
    fun theMostAccurateFreshFixWinsAndStopsTheMeasurementOnceItIsGood() {
        val good = fix(accuracy = 5f)
        val choice = GeoFixSelection.choose(listOf(fix(accuracy = 18f), good, fix(accuracy = 9f)))
        assertEquals(FixChoice.Usable(fix = good, isGoodEnoughToStop = true), choice)
    }

    @Test
    fun aFixWorseThanTwentyFiveMetresIsRejectedWithItsAccuracy() {
        val edge = fix(accuracy = 25f)
        assertEquals(
            FixChoice.Usable(fix = edge, isGoodEnoughToStop = false),
            GeoFixSelection.choose(listOf(edge)),
        )
        assertEquals(
            FixChoice.Rejected(SurveyProblem.PoorFix(PositiveMeters.require(26f))),
            GeoFixSelection.choose(listOf(fix(accuracy = 26f), fix(accuracy = 40f))),
        )
    }

    private fun fix(
        accuracy: Float?,
        ageMillis: Long = 0L,
    ): GeoFix =
        GeoFix(
            position = GeoFixture.HOME.copy(accuracyMeters = accuracy?.let { PositiveMeters.require(it) }),
            cameraPosition = Vec3.ZERO,
            ageMillis = ageMillis,
        )
}
