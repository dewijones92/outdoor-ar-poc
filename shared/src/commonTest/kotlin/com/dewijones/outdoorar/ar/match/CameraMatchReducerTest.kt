package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.PictureClock
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CameraMatchReducerTest {
    private val looking = CameraMatchState().then(CameraMatchAction.PictureStarted)

    @Test
    fun aMeasuredCameraGlidesInWithoutAJump() {
        var state = looking.then(found(lens = 71f, delayMs = 110.0))
        assertEquals(66f, state.inUse.lens.value)

        var frames = 0
        while (state.inUse.lens.value != 71f && frames < 1_000) {
            val next = state.after(16.0)
            assertTrue(abs(next.inUse.lens.value - state.inUse.lens.value) < 0.05f, "the lens jumped")
            assertTrue(abs(next.shownDelay() - state.shownDelay()) < 0.5, "the delay jumped")
            state = next
            frames++
        }

        assertEquals(71f, state.fov.angle.value)
        assertEquals(110.0, state.shownDelay())
        assertTrue(frames * 16.0 < 3_000.0, "it took ${frames * 16.0} ms")
    }

    @Test
    fun nothingMovesWhileTheFingerIsDown() {
        val measured = looking.then(found(lens = 71f, delayMs = 110.0))

        val held = measured.after(500.0, mayMove = false).after(500.0, mayMove = false)
        assertEquals(66f, held.inUse.lens.value)
        assertEquals(60.0, held.shownDelay())
        assertTrue(held.after(16.0).inUse.lens.value > 66f)
    }

    @Test
    fun aLensMatchedByHandAlwaysWins() {
        val byHand = looking.then(CameraMatchAction.MatchedByHand(fov(62f)))
        assertEquals(62f, byHand.fov.angle.value)

        val measured = byHand.then(found(lens = 71f, delayMs = 110.0))
        assertEquals(LensSource.MatchedByHand(fov(62f)), measured.lens)
        assertEquals(DelaySource.MeasuredByItself(PictureClock.SHOWN, 110.0), measured.delay)
        val restarted = byHand.then(CameraMatchAction.Remembered(CameraMatchMemory(fov(71f), delay = null)))
        assertEquals(62f, restarted.fov.angle.value)
        assertEquals(CameraMatchText.BY_HAND, CameraMatchText.explain(measured))
    }

    @Test
    fun puttingItBackKeepsTheStandardViewUntilTheAppIsOpenedAgain() {
        val putBack = looking.then(found(lens = 71f, delayMs = 110.0)).then(CameraMatchAction.PutBack)

        assertEquals(66f, putBack.fov.angle.value)
        assertEquals(60.0, putBack.shownDelay())
        assertNull(CameraMatchMemory.of(putBack))
        assertIs<MatchPhase.LeftAlone>(putBack.phase)
        val cameraAgain = putBack.then(CameraMatchAction.PictureStopped).then(CameraMatchAction.PictureStarted)
        assertIs<MatchPhase.LeftAlone>(cameraAgain.phase)
        assertEquals(CameraMatchText.LEFT_ALONE, CameraMatchText.explain(cameraAgain))
    }

    @Test
    fun aRefusalChangesNothingAndIsNoted() {
        val refusal = CameraVerdict.Refused(FitProblem.PAIRS_DISAGREE, FitFigures(pairs = 12, fittingShare = 0.4))

        val state = looking.then(CameraMatchAction.Judged(refusal, PictureClock.SHOWN))

        assertEquals(looking.copy(lastVerdict = refusal), state)
        val noted = CameraMatchText.forRecording(state, pairs = 12, problems = mapOf(PairProblem.UNLIKE to 3))
        assertTrue(noted.contains("lens_deg=66.00 lens_from=standard delay_from=usual match=looking"), noted)
        assertTrue(noted.contains("pairs_refused=unlike:3"), noted)
        assertTrue(noted.contains("refused=pairs-disagree from_pairs=12 fitting=0.40"), noted)
    }

    @Test
    fun itRestsWhenBothAreKnownAndChecksAgainLater() {
        val lensOnly = looking.then(found(lens = 71f, delayMs = null))
        assertIs<MatchPhase.Looking>(lensOnly.phase, "the delay is still wanted")
        val both = lensOnly.then(found(lens = 71.2f, delayMs = 110.0))
        assertIs<MatchPhase.Resting>(both.phase)
        assertEquals(71f, both.lens.fov.angle.value, "a small difference is no news")

        assertIs<MatchPhase.Resting>(both.after(CameraMatchReducer.REST_WHEN_KNOWN_MS - 1.0).phase)
        val later = both.after(CameraMatchReducer.REST_WHEN_KNOWN_MS + 1.0)
        assertIs<MatchPhase.Looking>(later.phase)
        assertEquals(74f, later.then(found(lens = 74f, delayMs = 110.0)).lens.fov.angle.value)
    }

    @Test
    fun itGivesUpForAWhileWhenNothingFits() {
        val tired =
            (1..CameraMatchReducer.MOST_ATTEMPTS).fold(looking) { state, _ -> state.then(CameraMatchAction.PairTried) }

        assertIs<MatchPhase.Resting>(tired.phase)
        assertIs<MatchPhase.Looking>(tired.after(CameraMatchReducer.REST_WHEN_UNKNOWN_MS).phase)
    }

    @Test
    fun aRememberedMatchIsUsedAtOnceAndNonsenseIsNot() {
        val measured = looking.then(found(lens = 71.25f, delayMs = 110.5))
        val text = assertNotNull(CameraMatchMemory.of(measured)).toText()
        assertEquals("v1 lens=71.25 clock=SHOWN delay=110.5", text)

        val memory = assertNotNull(CameraMatchMemory.parse(text))
        val restored = CameraMatchState().then(CameraMatchAction.Remembered(memory))
        assertEquals(71.25f, restored.fov.angle.value)
        assertEquals(110.5, restored.shownDelay())

        listOf("", "v2 lens=71.25", "v1", "v1 lens=5", "v1 lens=NaN", "v1 clock=SHOWN delay=9000", "v1 delay=20")
            .forEach { assertNull(CameraMatchMemory.parse(it), "'$it' was believed") }
    }

    private fun CameraMatchState.then(action: CameraMatchAction): CameraMatchState =
        CameraMatchReducer.reduce(this, action)

    private fun CameraMatchState.after(
        ms: Double,
        mayMove: Boolean = true,
    ): CameraMatchState = then(CameraMatchAction.TimePassed(atMs + ms, mayMove))

    private fun CameraMatchState.shownDelay(): Double = inUse.delay.delayFor(PictureClock.SHOWN)

    private fun fov(degrees: Float): LongSideFov = assertNotNull(LongSideFov.ofOrNull(Degrees(degrees)))

    private fun found(
        lens: Float,
        delayMs: Double?,
    ): CameraMatchAction =
        CameraMatchAction.Judged(CameraVerdict.Found(fov(lens), delayMs, FitFigures(pairs = 12)), PictureClock.SHOWN)
}
