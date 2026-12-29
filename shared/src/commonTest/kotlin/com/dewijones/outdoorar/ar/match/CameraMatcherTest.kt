package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.PictureClock
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CameraMatcherTest {
    private val matcher = CameraMatcher()

    @Test
    fun turningAndStoppingMeasuresTheLensAndTheDelay() {
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0).lookAround(matcher, seconds = 8.0, until = { it.knowsBoth })

        assertMeasured(lens = 72.0, delayMs = 110.0, clock = PictureClock.SHOWN)
        assertTrue(matcher.drainNews().last().contains("found_lens="))
        assertTrue(matcher.summary().contains("lens_from=itself delay_from=itself-shown match=resting"))
    }

    @Test
    fun aSlowPhoneMeasuresItsCameraToo() {
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, pictureCostMs = 230.0)
            .lookAround(matcher, seconds = 25.0, until = { it.knowsBoth })

        assertMeasured(lens = 72.0, delayMs = 110.0, clock = PictureClock.SHOWN)
    }

    @Test
    fun aNarrowLensAndAShortDelayAreMeasuredToo() {
        SimulatedPhone(lensDegrees = 52.0, delayMs = 20.0, clock = PictureClock.CAPTURED)
            .lookAround(matcher, seconds = 8.0, until = { it.knowsBoth })

        assertMeasured(lens = 52.0, delayMs = 20.0, clock = PictureClock.CAPTURED)
    }

    @Test
    fun aPhoneHeldSidewaysMeasuresTheSameLens() {
        SimulatedPhone(lensDegrees = 71.0, delayMs = 90.0, size = PixelSize(160, 90))
            .lookAround(matcher, seconds = 8.0, until = { it.knowsBoth })

        assertMeasured(lens = 71.0, delayMs = 90.0, clock = PictureClock.SHOWN)
    }

    @Test
    fun steadyTurningMeasuresTheLensButNeverGuessesTheDelay() {
        SimulatedPhone(lensDegrees = 60.0, delayMs = 120.0, yaw = Turning.steadily)
            .lookAround(matcher, seconds = 5.0, until = { it.lens is LensSource.MeasuredByItself })

        assertEquals(60f, assertIs<LensSource.MeasuredByItself>(matcher.state.lens).fov.angle.value, 1f)
        assertIs<DelaySource.Usual>(matcher.state.delay)
        assertTrue(matcher.summary().contains("found_delay_ms=unclear"), matcher.summary())
    }

    @Test
    fun aPlainSkyMeasuresNothing() {
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, look = { 200.0 }).lookAround(matcher, seconds = 5.0)

        assertNothingChanged(because = "plain:")
    }

    @Test
    fun aTurnThatIsTooSmallMeasuresNothing() {
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, yaw = Turning.barely, wobble = 0.2)
            .lookAround(matcher, seconds = 5.0)

        assertNothingChanged(because = "match_pairs=0")
        assertFalse(matcher.summary().contains("pairs_refused"), matcher.summary())
    }

    @Test
    fun somethingBigMovingInFrontMeasuresNothing() {
        val crowd: (Look) -> Double = { look ->
            if (look.acrossShare in 0.25..0.8) {
                val across = look.acrossShare + sin(look.takenAtMs / 400.0)
                TestPanorama.levelAt(Vec3(across.toFloat(), look.direction.y, -1f))
            } else {
                TestPanorama.levelAt(look.direction)
            }
        }
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, look = crowd).lookAround(matcher, seconds = 5.0)

        assertNothingChanged(because = "unlike:")
    }

    @Test
    fun walkingMeasuresNothing() {
        val walking: (Look) -> Double = { look ->
            wallAndGroundSeenFrom(Vec3(0f, 0f, (-look.takenAtMs / 700.0).toFloat()), look.direction, wallMeters = 12.0)
        }
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, look = walking).lookAround(matcher, seconds = 5.0)

        assertNothingChanged(because = "match_pairs=")
    }

    @Test
    fun aSmallSwayWhileTurningDoesNotSpoilTheAnswer() {
        val swaying: (Look) -> Double = { look ->
            val sway = Vec3((0.1 * sin(look.takenAtMs / 900.0)).toFloat(), 0f, 0f)
            wallAndGroundSeenFrom(sway, look.direction, wallMeters = 30.0)
        }
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, look = swaying)
            .lookAround(matcher, seconds = 8.0, until = { it.lens is LensSource.MeasuredByItself })

        assertEquals(72f, assertIs<LensSource.MeasuredByItself>(matcher.state.lens).fov.angle.value, 1f)
    }

    @Test
    fun anOutdoorPortraitHorizonWithSkyAndUnmeasuredCaptureDelayStillMatches() {
        val horizonBand: (Look) -> Double = { look ->
            when {
                look.direction.y > 0.14f -> 215.0
                look.direction.y < -0.17f -> 90.0
                else -> TestPanorama.levelAt(look.direction)
            }
        }
        SimulatedPhone(
            lensDegrees = 70.0,
            delayMs = 45.0,
            clock = PictureClock.CAPTURED,
            look = horizonBand,
        ).lookAround(matcher, seconds = 12.0, until = { it.knowsBoth })

        assertMeasured(lens = 70.0, delayMs = 45.0, clock = PictureClock.CAPTURED)
    }

    @Test
    fun partialPairsSurviveARestPauseAfterManyRefusedPairs() {
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0)
            .lookAround(matcher, seconds = 5.0, until = { matcher.summary().contains("match_pairs=5") })
        assertTrue(matcher.summary().contains("match_pairs=5"), matcher.summary())
        assertIs<LensSource.Standard>(matcher.state.lens)

        val pausedFromMs = matcher.state.atMs
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0, look = { 200.0 })
            .lookAround(
                matcher,
                seconds = 60.0,
                startAtMs = pausedFromMs + 16.0,
                until = { it.phase is MatchPhase.Resting },
            )
        assertIs<MatchPhase.Resting>(matcher.state.phase)
        assertFalse(
            matcher.summary().contains("match_pairs=0"),
            "partial pairs should survive rest: ${matcher.summary()}",
        )
        assertTrue(matcher.drainNews().any { it.contains("camera match paused") })

        val wakeAtMs = matcher.state.atMs + CameraMatchReducer.REST_WHEN_UNKNOWN_MS + 100.0
        matcher.timePassed(wakeAtMs, mayMove = true)
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0)
            .lookAround(matcher, seconds = 6.0, startAtMs = wakeAtMs + 16.0, until = { it.knowsBoth })

        assertMeasured(lens = 72.0, delayMs = 110.0, clock = PictureClock.SHOWN)
    }

    @Test
    fun noPictureIsAskedForWhenThereIsNothingToLearn() {
        assertFalse(matcher.wantsPicture(1_000.0), "there is no camera yet")
        SimulatedPhone(lensDegrees = 72.0, delayMs = 110.0).lookAround(matcher, seconds = 8.0, until = { it.knowsBoth })
        val foundAtMs = matcher.state.atMs

        assertFalse(matcher.wantsPicture(foundAtMs + 5_000.0), "the answer is known")
        matcher.timePassed(foundAtMs + CameraMatchReducer.REST_WHEN_KNOWN_MS + 1_000.0, mayMove = true)
        assertTrue(matcher.wantsPicture(foundAtMs + CameraMatchReducer.REST_WHEN_KNOWN_MS + 1_000.0), "it checks again")
        matcher.pictureStopped()
        assertFalse(matcher.wantsPicture(foundAtMs + 200_000.0), "the camera is off")
    }

    private fun assertMeasured(
        lens: Double,
        delayMs: Double,
        clock: PictureClock,
    ) {
        assertEquals(lens.toFloat(), assertIs<LensSource.MeasuredByItself>(matcher.state.lens).fov.angle.value, 1f)
        val delay = assertIs<DelaySource.MeasuredByItself>(matcher.state.delay)
        assertEquals(delayMs, delay.delayMs, 10.0)
        assertEquals(clock, delay.clock)
    }

    private fun assertNothingChanged(because: String) {
        assertIs<LensSource.Standard>(matcher.state.lens)
        assertIs<DelaySource.Usual>(matcher.state.delay)
        assertNull(CameraMatchMemory.of(matcher.state))
        assertTrue(matcher.summary().contains(because), matcher.summary())
    }
}
