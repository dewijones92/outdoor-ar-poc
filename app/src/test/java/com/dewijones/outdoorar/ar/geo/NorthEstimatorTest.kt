package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NorthEstimatorTest {
    @Test
    fun findsTheTurnBetweenTheCompassAndTheTrackingWorldWhileThePhoneMoves() {
        val ready = ready(measure(northAt = { 70f }, trackedYawAt = { seconds -> -30f + 20f * seconds }))

        assertEquals(70f, ready.magneticNorth.value, 0.1f)
        assertEquals(0f, ready.spread.value, 0.1f)
        assertEquals(CompassTrust.GOOD, ready.trust)
    }

    @Test
    fun averagesAcrossTheHalfTurnInsteadOfThroughZero() {
        val ready = ready(measure(northAt = { seconds -> 176f + 4f * seconds }))

        assertEquals(180f, abs(ready.magneticNorth.value), 0.1f)
        assertEquals(2.3f, ready.spread.value, 0.1f)
    }

    @Test
    fun widelySpreadSamplesAreRejected() {
        val reading = measure(northAt = { seconds -> -10f + 10f * seconds }).reading()

        val problem = (reading as NorthReading.NotReady).problem
        assertTrue("Expected an unsteady compass but was $problem", problem is SurveyProblem.CompassUnsteady)
    }

    @Test
    fun anUnreliableCompassIsRejectedAndItsSamplesAreNotKept() {
        val estimator = measure(northAt = { 20f }, trust = CompassTrust.UNRELIABLE)
        assertEquals(NorthReading.NotReady(SurveyProblem.CompassUnreliable), estimator.reading())

        feed(estimator, northAt = { 50f }, startSeconds = 3f)
        assertEquals(50f, ready(estimator).magneticNorth.value, 0.1f)
    }

    @Test
    fun aLowAccuracyCompassIsUsedButMarked() {
        assertEquals(CompassTrust.LOW, ready(measure(northAt = { 20f }, trust = CompassTrust.LOW)).trust)
    }

    @Test
    fun needsASteadyPhoneForTheWholeWindow() {
        assertEquals(NorthReading.NotReady(SurveyProblem.CompassSilent), NorthEstimator().reading())

        val spinning = measure(northAt = { 20f }, trackedYawAt = { seconds -> 60f * seconds })
        assertEquals(NorthReading.NotReady(SurveyProblem.PhoneTurning), spinning.reading())

        val tooShort = NorthEstimator()
        feed(tooShort, northAt = { 20f }, samples = 50)
        assertEquals(NorthReading.NotReady(SurveyProblem.PhoneTurning), tooShort.reading())
    }

    @Test
    fun eastwardDeclinationIsAddedToMagneticNorth() {
        val outcome =
            SurveyOutcome.from(
                fix = usableFix(),
                north = NorthReading.Ready(Degrees(178f), spread = Degrees(1f), trust = CompassTrust.GOOD),
                declinationAt = { Degrees(3f) },
            )
        assertEquals(-179f, (outcome as SurveyOutcome.Measured).survey.trueNorth.value, 1e-3f)
    }

    @Test
    fun aMissingPositionOrCompassFailsTheMeasurement() {
        val north = NorthReading.Ready(Degrees.ZERO, spread = Degrees.ZERO, trust = CompassTrust.GOOD)
        assertEquals(
            SurveyOutcome.Failed(SurveyProblem.NoFix),
            SurveyOutcome.from(FixChoice.Rejected(SurveyProblem.NoFix), north) { Degrees.ZERO },
        )
        assertEquals(
            SurveyOutcome.Failed(SurveyProblem.CompassUnreliable),
            SurveyOutcome.from(usableFix(), NorthReading.NotReady(SurveyProblem.CompassUnreliable)) { Degrees.ZERO },
        )
    }

    private fun usableFix(): FixChoice =
        FixChoice.Usable(
            fix = GeoFix(position = GeoFixture.HOME, cameraPosition = Vec3.ZERO, ageMillis = 0L),
            isGoodEnoughToStop = true,
        )

    private fun ready(estimator: NorthEstimator): NorthReading.Ready {
        val reading = estimator.reading()
        return reading as? NorthReading.Ready ?: error("Expected a north reading but was $reading")
    }

    private fun measure(
        northAt: (Float) -> Float,
        trackedYawAt: (Float) -> Float = { 15f },
        trust: CompassTrust = CompassTrust.GOOD,
    ): NorthEstimator = NorthEstimator().also { feed(it, northAt, trackedYawAt, trust) }

    private fun feed(
        estimator: NorthEstimator,
        northAt: (Float) -> Float,
        trackedYawAt: (Float) -> Float = { 15f },
        trust: CompassTrust = CompassTrust.GOOD,
        startSeconds: Float = 0f,
        samples: Int = 101,
    ) {
        repeat(samples) { index ->
            val seconds = index * 0.02f
            val trackedYaw = trackedYawAt(seconds)
            val pitch = Degrees(-25f)
            estimator.add(
                compass = ViewportFixture.orientation(yaw = Degrees(trackedYaw + northAt(seconds)), pitch = pitch),
                tracked = ViewportFixture.orientation(yaw = Degrees(trackedYaw), pitch = pitch),
                trust = trust,
                timestampNanos = (startSeconds * 1_000_000_000L).toLong() + index * 20_000_000L,
            )
        }
    }
}
