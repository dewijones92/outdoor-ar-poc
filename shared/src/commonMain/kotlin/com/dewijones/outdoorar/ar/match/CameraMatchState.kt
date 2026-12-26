package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.PictureClock
import com.dewijones.outdoorar.ar.math.PictureTiming
import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.math.abs
import kotlin.math.sign

sealed interface LensSource {
    val fov: LongSideFov

    data object Standard : LensSource {
        override val fov = LongSideFov.PIXEL_7
    }

    data class MatchedByHand(override val fov: LongSideFov) : LensSource

    data class MeasuredByItself(override val fov: LongSideFov) : LensSource
}

sealed interface DelaySource {
    data object Usual : DelaySource

    data class MeasuredByItself(
        val clock: PictureClock,
        val delayMs: Double,
    ) : DelaySource

    fun delayFor(clock: PictureClock): Double =
        when (this) {
            is Usual -> clock.usualDelayMs
            is MeasuredByItself -> if (this.clock == clock) delayMs else clock.usualDelayMs
        }
}

sealed interface MatchPhase {
    data object NoPicture : MatchPhase

    data class Looking(val attempts: Int = 0) : MatchPhase

    data class Resting(val untilMs: Double) : MatchPhase

    data object LeftAlone : MatchPhase
}

data class CameraInUse(
    val lens: Degrees,
    val delay: DelaySource,
)

data class CameraMatchState(
    val phase: MatchPhase = MatchPhase.NoPicture,
    val lens: LensSource = LensSource.Standard,
    val delay: DelaySource = DelaySource.Usual,
    val inUse: CameraInUse = CameraInUse(LensSource.Standard.fov.angle, DelaySource.Usual),
    val lastVerdict: CameraVerdict? = null,
    val isLeftAlone: Boolean = false,
    val atMs: Double = 0.0,
) {
    val fov: LongSideFov
        get() = LongSideFov.ofOrNull(inUse.lens) ?: lens.fov

    val isLooking: Boolean
        get() = phase is MatchPhase.Looking

    val knowsBoth: Boolean
        get() = lens !is LensSource.Standard && delay is DelaySource.MeasuredByItself
}

sealed interface CameraMatchAction {
    data object PictureStarted : CameraMatchAction

    data object PictureStopped : CameraMatchAction

    data object PairTried : CameraMatchAction

    data class Judged(
        val verdict: CameraVerdict,
        val clock: PictureClock,
    ) : CameraMatchAction

    data class Remembered(val memory: CameraMatchMemory) : CameraMatchAction

    data class MatchedByHand(val fov: LongSideFov) : CameraMatchAction

    data object PutBack : CameraMatchAction

    data class TimePassed(
        val nowMs: Double,
        val mayMove: Boolean,
    ) : CameraMatchAction
}

object CameraMatchReducer {
    const val MOST_ATTEMPTS = 120
    const val REST_WHEN_KNOWN_MS = 100_000.0
    const val REST_WHEN_UNKNOWN_MS = 30_000.0
    private const val SMALLEST_LENS_CHANGE = 0.4f
    private const val SMALLEST_DELAY_CHANGE_MS = 4.0
    private const val LENS_DEGREES_PER_SECOND = 2.5
    private const val DELAY_MS_PER_SECOND = 25.0
    private const val LONGEST_STEP_MS = 100.0
    private const val MS_PER_SECOND = 1_000.0

    fun reduce(
        state: CameraMatchState,
        action: CameraMatchAction,
    ): CameraMatchState =
        when (action) {
            is CameraMatchAction.PictureStarted -> state.copy(phase = state.phaseWithPicture())
            is CameraMatchAction.PictureStopped -> state.copy(phase = MatchPhase.NoPicture)
            is CameraMatchAction.PairTried -> state.tried()
            is CameraMatchAction.Judged -> state.judged(action)
            is CameraMatchAction.Remembered -> state.remembering(action.memory)
            is CameraMatchAction.MatchedByHand ->
                state.copy(
                    lens = LensSource.MatchedByHand(action.fov),
                    inUse = state.inUse.copy(lens = action.fov.angle),
                )
            is CameraMatchAction.PutBack ->
                CameraMatchState(
                    phase = if (state.phase is MatchPhase.NoPicture) state.phase else MatchPhase.LeftAlone,
                    isLeftAlone = true,
                    atMs = state.atMs,
                )
            is CameraMatchAction.TimePassed -> state.passed(action)
        }

    private fun CameraMatchState.phaseWithPicture(): MatchPhase =
        if (isLeftAlone) MatchPhase.LeftAlone else MatchPhase.Looking()

    private fun CameraMatchState.tried(): CameraMatchState {
        val looking = phase as? MatchPhase.Looking ?: return this
        val next = looking.attempts + 1
        return copy(phase = if (next < MOST_ATTEMPTS) MatchPhase.Looking(next) else rest())
    }

    private fun CameraMatchState.rest(): MatchPhase {
        val knowsSomething = lens !is LensSource.Standard || delay is DelaySource.MeasuredByItself
        return MatchPhase.Resting(atMs + if (knowsSomething) REST_WHEN_KNOWN_MS else REST_WHEN_UNKNOWN_MS)
    }

    private fun CameraMatchState.judged(action: CameraMatchAction.Judged): CameraMatchState {
        if (!isLooking) return this
        return when (val verdict = action.verdict) {
            is CameraVerdict.Refused -> copy(lastVerdict = verdict)
            is CameraVerdict.Found -> {
                val found =
                    copy(
                        lens = lens.updatedTo(verdict.fov),
                        delay = verdict.delayMs?.let { delay.updatedTo(action.clock, it) } ?: delay,
                        lastVerdict = verdict,
                    )
                if (verdict.delayMs == null) found else found.copy(phase = found.rest())
            }
        }
    }

    private fun LensSource.updatedTo(fov: LongSideFov): LensSource =
        when (this) {
            is LensSource.MatchedByHand -> this
            is LensSource.Standard -> LensSource.MeasuredByItself(fov)
            is LensSource.MeasuredByItself ->
                if ((fov.angle - this.fov.angle).abs().value > SMALLEST_LENS_CHANGE) {
                    LensSource.MeasuredByItself(fov)
                } else {
                    this
                }
        }

    private fun DelaySource.updatedTo(
        clock: PictureClock,
        delayMs: Double,
    ): DelaySource {
        val isTheSame =
            this is DelaySource.MeasuredByItself && this.clock == clock &&
                abs(this.delayMs - delayMs) <= SMALLEST_DELAY_CHANGE_MS
        return if (isTheSame) this else DelaySource.MeasuredByItself(clock, delayMs)
    }

    private fun CameraMatchState.remembering(memory: CameraMatchMemory): CameraMatchState {
        val rememberedLens = memory.fov?.let(LensSource::MeasuredByItself)
        val nextLens = if (lens is LensSource.MatchedByHand) lens else rememberedLens ?: lens
        val nextDelay = memory.delay ?: delay
        return copy(lens = nextLens, delay = nextDelay, inUse = CameraInUse(nextLens.fov.angle, nextDelay))
    }

    private fun CameraMatchState.passed(action: CameraMatchAction.TimePassed): CameraMatchState {
        val sinceMs = (action.nowMs - atMs).coerceIn(0.0, LONGEST_STEP_MS)
        val isRested = phase is MatchPhase.Resting && action.nowMs >= phase.untilMs
        return copy(
            atMs = action.nowMs,
            phase = if (isRested) MatchPhase.Looking() else phase,
            inUse = if (action.mayMove) inUse.movedToward(lens, delay, sinceMs / MS_PER_SECOND) else inUse,
        )
    }

    private fun CameraInUse.movedToward(
        wantedLens: LensSource,
        wantedDelay: DelaySource,
        seconds: Double,
    ): CameraInUse =
        CameraInUse(
            lens =
                Degrees(
                    stepped(
                        from = lens.value.toDouble(),
                        to = wantedLens.fov.angle.value.toDouble(),
                        largestStep = LENS_DEGREES_PER_SECOND * seconds,
                    ).toFloat(),
                ),
            delay =
                when (wantedDelay) {
                    is DelaySource.Usual -> wantedDelay
                    is DelaySource.MeasuredByItself ->
                        wantedDelay.copy(
                            delayMs =
                                stepped(
                                    from = delay.delayFor(wantedDelay.clock),
                                    to = wantedDelay.delayMs,
                                    largestStep = DELAY_MS_PER_SECOND * seconds,
                                ),
                        )
                },
        )

    private fun stepped(
        from: Double,
        to: Double,
        largestStep: Double,
    ): Double = if (abs(to - from) <= largestStep) to else from + (to - from).sign * largestStep
}

data class CameraMatchMemory(
    val fov: LongSideFov?,
    val delay: DelaySource.MeasuredByItself?,
) {
    fun toText(): String =
        listOfNotNull(
            VERSION,
            fov?.let { "$LENS=${FixedDecimal.format(it.angle.value, 2)}" },
            delay?.let { "$CLOCK=${it.clock.name}" },
            delay?.let { "$DELAY=${FixedDecimal.format(it.delayMs, 1)}" },
        ).joinToString(" ")

    companion object {
        private const val VERSION = "v1"
        private const val LENS = "lens"
        private const val CLOCK = "clock"
        private const val DELAY = "delay"

        fun of(state: CameraMatchState): CameraMatchMemory? {
            val fov = (state.lens as? LensSource.MeasuredByItself)?.fov
            val delay = state.delay as? DelaySource.MeasuredByItself
            return if (fov == null && delay == null) null else CameraMatchMemory(fov, delay)
        }

        fun parse(text: String): CameraMatchMemory? {
            val words = text.split(" ")
            if (words.first() != VERSION) return null
            val values = words.drop(1).associate { it.substringBefore("=") to it.substringAfter("=") }
            val fov = values[LENS]?.toFloatOrNull()?.let { LongSideFov.ofOrNull(Degrees(it)) }
            val clock = PictureClock.entries.firstOrNull { it.name == values[CLOCK] }
            val delayMs =
                values[DELAY]?.toDoubleOrNull()?.takeIf {
                    it >= PictureTurns.SHORTEST_DELAY_MS && it <= PictureTiming.LONGEST_DELAY_MS
                }
            val delay = if (clock != null && delayMs != null) DelaySource.MeasuredByItself(clock, delayMs) else null
            return if (fov == null && delay == null) null else CameraMatchMemory(fov, delay)
        }
    }
}
