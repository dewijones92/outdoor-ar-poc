package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SurveySessionTest {
    @Test
    fun aSurveyThatNeverSawThePhoneTrackingFailsAsNotTracking() {
        assertEquals(SurveyOutcome.Failed(SurveyProblem.NotTracking), SurveySession().outcome { Degrees.ZERO })
    }

    @Test
    fun aSteadyCompassAndTwoAgreeingFixesCompleteTheSurvey() {
        val session = SurveySession()

        assertFalse(session.addFix(fix(atMillis = 0L)))
        assertTrue(session.addFix(fix(atMillis = 1_000L)))
        assertTrue(session.hasGoodEnoughFix)
        assertFalse(session.isComplete)

        val northFoundAfter = feedCompass(session, magneticNorth = Degrees(40f))
        assertNotNull(northFoundAfter)
        assertTrue(session.isComplete)

        val survey = (session.outcome { Degrees(2f) } as SurveyOutcome.Measured).survey
        assertEquals(42f, survey.trueNorth.value, 0.2f)
        assertTrue(survey.isPositionConfirmed)
        assertTrue(survey.isNorthSettled)
    }

    @Test
    fun compassSamplesAfterNorthIsFoundAreIgnored() {
        val session = SurveySession()
        assertNotNull(feedCompass(session, magneticNorth = Degrees(40f)))
        val first = assertNotNull(session.north)

        assertNull(feedCompass(session, magneticNorth = Degrees(90f), startNanos = 10_000_000_000L))
        assertEquals(first, session.north)
    }

    @Test
    fun withoutCompassTrustNoNorthIsMeasuredButThePoseCounts() {
        val session = SurveySession()
        val orientation = ViewportFixture.orientation()

        assertFalse(session.addCompass(orientation, orientation, trust = null, timestampNanos = 0L))
        assertNull(session.north)
        assertEquals(
            SurveyOutcome.Failed(SurveyProblem.NoFix),
            session.outcome { Degrees.ZERO },
        )
    }

    @Test
    fun headingAccuracyMapsToCompassTrust() {
        assertEquals(CompassTrust.GOOD, CompassTrust.fromHeadingAccuracy(null))
        assertEquals(CompassTrust.GOOD, CompassTrust.fromHeadingAccuracy(PreciseDegrees(Double.NaN)))
        assertEquals(CompassTrust.UNRELIABLE, CompassTrust.fromHeadingAccuracy(PreciseDegrees(-1.0)))
        assertEquals(CompassTrust.GOOD, CompassTrust.fromHeadingAccuracy(PreciseDegrees(10.0)))
        assertEquals(CompassTrust.GOOD, CompassTrust.fromHeadingAccuracy(PreciseDegrees(15.0)))
        assertEquals(CompassTrust.LOW, CompassTrust.fromHeadingAccuracy(PreciseDegrees(30.0)))
    }

    @Test
    fun aCompassSamplePairsWithATrackedPoseAtMostOneTenthOfASecondApart() {
        assertTrue(CompassPairing.isPaired(compassAtNanos = 1_100_000_000L, trackedAtNanos = 1_000_000_000L))
        assertTrue(CompassPairing.isPaired(compassAtNanos = 900_000_000L, trackedAtNanos = 1_000_000_000L))
        assertFalse(CompassPairing.isPaired(compassAtNanos = 1_100_000_001L, trackedAtNanos = 1_000_000_000L))
        assertFalse(CompassPairing.isPaired(compassAtNanos = 0L, trackedAtNanos = 1_000_000_000L))
    }

    private fun fix(atMillis: Long): GeoFix =
        GeoFix(
            position = GeoFixture.HOME,
            cameraPosition = Vec3.ZERO,
            measuredAtMillis = atMillis,
            ageMillis = 0L,
        )

    private fun feedCompass(
        session: SurveySession,
        magneticNorth: Degrees,
        startNanos: Long = 0L,
    ): Int? {
        val tracked = ViewportFixture.orientation(yaw = Degrees(15f), pitch = Degrees(-25f))
        val compass = ViewportFixture.orientation(yaw = Degrees(15f) + magneticNorth, pitch = Degrees(-25f))
        for (index in 0..SAMPLES) {
            val found =
                session.addCompass(
                    compass = compass,
                    tracked = tracked,
                    trust = CompassTrust.GOOD,
                    timestampNanos = startNanos + index * SAMPLE_GAP_NANOS,
                )
            if (found) return index
        }
        return null
    }

    private companion object {
        const val SAMPLES = 400
        const val SAMPLE_GAP_NANOS = 20_000_000L
    }
}
