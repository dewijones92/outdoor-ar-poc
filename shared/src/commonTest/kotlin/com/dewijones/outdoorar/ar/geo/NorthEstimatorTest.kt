package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class NorthEstimatorTest {
    private class Finish(
        val afterSeconds: Float,
        val north: NorthReading.Ready,
    )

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
    fun aSettledCompassFinishesInAboutTwoSeconds() {
        val finish = requireNotNull(measureUntilFinal(northAt = { 70f }))

        assertEquals(1.9f, finish.afterSeconds, 0.15f)
        assertEquals(70f, finish.north.magneticNorth.value, 0.1f)
        assertEquals(CompassTrust.GOOD, finish.north.trust)
        assertTrue(finish.north.isSettled)
    }

    @Test
    fun aConvergingCompassIsNotAcceptedUntilItHasSettled() {
        val converging = { seconds: Float -> 15f * exp(-seconds / 1.5f) }
        val afterTwoSeconds = ready(measure(northAt = converging))
        assertFalse(afterTwoSeconds.isSettled)

        val finish = requireNotNull(measureUntilFinal(northAt = converging))
        assertTrue("Finished after ${finish.afterSeconds} s", finish.afterSeconds in 4.5f..7.5f)
        assertEquals(0f, finish.north.magneticNorth.value, 1f)
        assertEquals(CompassTrust.GOOD, finish.north.trust)
        assertTrue(finish.north.isSettled)
    }

    @Test
    fun aNoisyButSteadyCompassIsAcceptedAtTheCutOffWithLowTrust() {
        val noisy = { seconds: Float -> 40f + 3f * sin(2f * PI.toFloat() * seconds) }
        val finish = requireNotNull(measureUntilFinal(northAt = noisy))

        assertEquals(8f, finish.afterSeconds, 0.1f)
        assertEquals(40f, finish.north.magneticNorth.value, 0.2f)
        assertEquals(CompassTrust.LOW, finish.north.trust)
        assertFalse(finish.north.isSettled)
    }

    @Test
    fun aSlowSteadyDriftIsNotSettledEvenWithASmallSpread() {
        val finish = requireNotNull(measureUntilFinal(northAt = { seconds -> 0.8f * seconds }))

        assertEquals(8f, finish.afterSeconds, 0.1f)
        assertTrue("Spread was ${finish.north.spread}", finish.north.spread < Degrees(1f))
        assertFalse(finish.north.isSettled)
        assertEquals(CompassTrust.LOW, finish.north.trust)
    }

    @Test
    fun aWidelySpreadCompassIsNotAcceptedEvenAfterTheCutOff() {
        assertNull(measureUntilFinal(northAt = { seconds -> 10f * seconds }))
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
                north = settledNorth(Degrees(178f)),
                declinationAt = { Degrees(3f) },
            )
        assertEquals(-179f, (outcome as SurveyOutcome.Measured).survey.trueNorth.value, 1e-3f)
    }

    @Test
    fun aMissingPositionOrCompassFailsTheMeasurement() {
        assertEquals(
            SurveyOutcome.Failed(SurveyProblem.NoFix),
            SurveyOutcome.from(FixChoice.Rejected(SurveyProblem.NoFix), settledNorth(Degrees.ZERO)) { Degrees.ZERO },
        )
        assertEquals(
            SurveyOutcome.Failed(SurveyProblem.CompassUnreliable),
            SurveyOutcome.from(usableFix(), NorthReading.NotReady(SurveyProblem.CompassUnreliable)) { Degrees.ZERO },
        )
    }

    private fun usableFix(): FixChoice =
        FixChoice.Usable(
            fix =
                GeoFix(
                    position = GeoFixture.HOME,
                    cameraPosition = Vec3.ZERO,
                    measuredAtMillis = 0L,
                    ageMillis = 0L,
                ),
            isConfirmed = true,
            isGoodEnoughToStop = true,
        )

    private fun settledNorth(magneticNorth: Degrees): NorthReading =
        NorthReading.Ready(
            magneticNorth = magneticNorth,
            spread = Degrees.ZERO,
            trust = CompassTrust.GOOD,
            isSettled = true,
        )

    private fun measureUntilFinal(northAt: (Float) -> Float): Finish? {
        val estimator = NorthEstimator()
        for (index in 0..700) {
            val seconds = index * 0.02f
            feed(estimator, northAt = { northAt(seconds) }, startSeconds = seconds, samples = 1)
            estimator.finalReadingOrNull()?.let { return Finish(afterSeconds = seconds, north = it) }
        }
        return null
    }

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
