package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.PictureClock
import com.dewijones.outdoorar.ar.text.FixedDecimal

object CameraMatchText {
    const val NOT_YET =
        "The app matches itself to this phone's camera while you look around. It hasn't yet: turn slowly from side " +
            "to side a few times, and stop now and then."
    const val BY_ITSELF = "The app has matched itself to this phone's camera."
    const val BY_HAND = "You matched the camera yourself, so the app keeps to that."
    const val LEFT_ALONE = "The standard view is on. The app matches itself to the camera again next time you open it."

    fun explain(state: CameraMatchState): String =
        when (state.lens) {
            is LensSource.MatchedByHand -> BY_HAND
            is LensSource.MeasuredByItself -> BY_ITSELF
            is LensSource.Standard -> if (state.isLeftAlone) LEFT_ALONE else NOT_YET
        }

    fun forRecording(
        state: CameraMatchState,
        pairs: Int,
        problems: Map<PairProblem, Int>,
    ): String =
        listOfNotNull(
            "lens_deg=${FixedDecimal.format(state.inUse.lens.value, 2)}",
            "lens_from=${lensLabel(state.lens)}",
            "delay_from=${delayLabel(state.delay)}",
            "match=${phaseLabel(state.phase)}",
            "match_pairs=$pairs",
            problems
                .takeIf { it.isNotEmpty() }
                ?.entries
                ?.joinToString(separator = ",", prefix = "pairs_refused=") { "${it.key.label}:${it.value}" },
            state.lastVerdict?.let { "last_match=(${of(it)})" },
        ).joinToString(" ")

    fun of(verdict: CameraVerdict): String {
        val figures = verdict.figures
        val measured =
            "from_pairs=${figures.pairs} fitting=${FixedDecimal.format(figures.fittingShare, 2)} " +
                "lens_sd=${FixedDecimal.format(figures.lensDeviation.value, 2)} " +
                "delay_sd_ms=${FixedDecimal.format(figures.delayDeviationMs, 1)}"
        return when (verdict) {
            is CameraVerdict.Refused -> "refused=${verdict.problem.label} $measured"
            is CameraVerdict.Found -> {
                val delay = verdict.delayMs?.let { FixedDecimal.format(it, 1) } ?: "unclear"
                "found_lens=${FixedDecimal.format(verdict.fov.angle.value, 2)} found_delay_ms=$delay $measured"
            }
        }
    }

    private fun lensLabel(source: LensSource): String =
        when (source) {
            is LensSource.Standard -> "standard"
            is LensSource.MatchedByHand -> "hand"
            is LensSource.MeasuredByItself -> "itself"
        }

    private fun delayLabel(source: DelaySource): String =
        when (source) {
            is DelaySource.Usual -> "usual"
            is DelaySource.MeasuredByItself ->
                when (source.clock) {
                    PictureClock.CAPTURED -> "itself-captured"
                    PictureClock.SHOWN -> "itself-shown"
                }
        }

    private fun phaseLabel(phase: MatchPhase): String =
        when (phase) {
            is MatchPhase.NoPicture -> "no-picture"
            is MatchPhase.Looking -> "looking"
            is MatchPhase.Resting -> "resting"
            is MatchPhase.LeftAlone -> "left-alone"
        }
}
