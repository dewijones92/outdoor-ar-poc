package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class FitProblem(val label: String) {
    NOT_ENOUGH_PAIRS("not-enough-pairs"),
    PAIRS_DISAGREE("pairs-disagree"),
    UNCLEAR("unclear"),
    OUT_OF_RANGE("out-of-range"),
}

data class FitFigures(
    val pairs: Int,
    val fittingShare: Double = 0.0,
    val lensDeviation: Degrees = Degrees.ZERO,
    val delayDeviationMs: Double = 0.0,
)

sealed interface CameraVerdict {
    val figures: FitFigures

    data class Found(
        val fov: LongSideFov,
        val delayMs: Double?,
        override val figures: FitFigures,
    ) : CameraVerdict

    data class Refused(
        val problem: FitProblem,
        override val figures: FitFigures,
    ) : CameraVerdict
}

// One lens angle and one picture delay have to explain where everything went in all the pairs of pictures at once.
object CameraFit {
    const val FEWEST_PAIRS = 10
    private const val SMALLEST_FITTING_SHARE = 0.75
    private const val LARGEST_COMMON_MISS_PX = 1.2
    private const val LARGEST_SPREAD_PX = 0.45
    private const val SMALLEST_ERROR_PX = 0.5
    private const val ERROR_PER_COMMON_MISS = 1.5
    private const val LARGEST_LENS_DEVIATION = 0.6
    private const val LARGEST_LENS_DISAGREEMENT = 1.0
    private const val LARGEST_DELAY_DEVIATION_MS = 5.0
    private const val LARGEST_DELAY_DISAGREEMENT_MS = 12.0
    private const val DELAY_EDGE_MS = 5.0

    fun judge(matches: List<PictureMatch>): CameraVerdict {
        if (matches.size < FEWEST_PAIRS) {
            return CameraVerdict.Refused(FitProblem.NOT_ENOUGH_PAIRS, FitFigures(matches.size))
        }
        val whole = LeastSquares(matches).solve(startNear = null)
        val misses = matches.map { PairMiss.of(it, whole) }
        val fitting = misses.count { it.common < LARGEST_COMMON_MISS_PX && it.spread < LARGEST_SPREAD_PX }
        val errorPx = max(SMALLEST_ERROR_PX, ERROR_PER_COMMON_MISS * median(misses.map { it.common }))
        val figures =
            FitFigures(
                pairs = matches.size,
                fittingShare = fitting.toDouble() / matches.size,
                lensDeviation = Degrees((whole.lensDeviationPerPx * errorPx).toFloat()),
                delayDeviationMs = whole.delayDeviationPerPx * errorPx,
            )
        val halves = matches.withIndex().partition { it.index % 2 == 0 }
        val even = LeastSquares(halves.first.map { it.value }).solve(startNear = whole)
        val odd = LeastSquares(halves.second.map { it.value }).solve(startNear = whole)
        return verdict(whole, figures, lensGap = abs(even.lens - odd.lens), delayGap = abs(even.delayMs - odd.delayMs))
    }

    private fun verdict(
        whole: Solution,
        figures: FitFigures,
        lensGap: Double,
        delayGap: Double,
    ): CameraVerdict {
        val fov = LongSideFov.ofOrNull(Degrees(whole.lens.toFloat()))
        val isLensClear = figures.lensDeviation.value < LARGEST_LENS_DEVIATION && lensGap < LARGEST_LENS_DISAGREEMENT
        return when {
            figures.fittingShare < SMALLEST_FITTING_SHARE -> CameraVerdict.Refused(FitProblem.PAIRS_DISAGREE, figures)
            !isLensClear -> CameraVerdict.Refused(FitProblem.UNCLEAR, figures)
            fov == null -> CameraVerdict.Refused(FitProblem.OUT_OF_RANGE, figures)
            else -> {
                val isInRange =
                    whole.delayMs > PictureTurns.SHORTEST_DELAY_MS + DELAY_EDGE_MS &&
                        whole.delayMs < PictureTurns.LONGEST_DELAY_MS - DELAY_EDGE_MS
                val isDelayClear =
                    figures.delayDeviationMs < LARGEST_DELAY_DEVIATION_MS && delayGap < LARGEST_DELAY_DISAGREEMENT_MS
                CameraVerdict.Found(fov, whole.delayMs.takeIf { isInRange && isDelayClear }, figures)
            }
        }
    }
}

internal class Solution(
    val lens: Double,
    val delayMs: Double,
    val lensDeviationPerPx: Double,
    val delayDeviationPerPx: Double,
)

private class PairMiss(
    val common: Double,
    val spread: Double,
) {
    companion object {
        fun of(
            match: PictureMatch,
            solution: Solution,
        ): PairMiss {
            val misses = match.misses(solution.lens, solution.delayMs)
            val points = match.points.indices
            val middleX = median(points.map { misses[2 * it] })
            val middleY = median(points.map { misses[2 * it + 1] })
            return PairMiss(
                common = hypot(middleX, middleY),
                spread = median(points.map { hypot(misses[2 * it] - middleX, misses[2 * it + 1] - middleY) }),
            )
        }
    }
}

private const val NOT_IN_VIEW_PX = 99.0

// How far each point was found from where the lens angle and the delay put it: across, then down, for every point.
private fun PictureMatch.misses(
    lens: Double,
    delayMs: Double,
): DoubleArray {
    val view = TurnedView(turnFor(delayMs), size, lens)
    val misses = DoubleArray(points.size * 2) { NOT_IN_VIEW_PX }
    points.forEachIndexed { index, point ->
        if (view.project(point.x, point.y)) {
            misses[2 * index] = point.foundX - view.x
            misses[2 * index + 1] = point.foundY - view.y
        }
    }
    return misses
}

private fun PictureMatch.turnFor(delayMs: Double): UnitQuaternion = turns.forDelay(delayMs)

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2.0
}

private class LeastSquares(private val matches: List<PictureMatch>) {
    private var lens = 0.0
    private var delayMs = 0.0

    fun solve(startNear: Solution?): Solution {
        if (startNear == null) {
            startOnGrid()
        } else {
            lens = startNear.lens
            delayMs = startNear.delayMs
        }
        var sums = Sums()
        repeat(STEPS) { step ->
            sums = Sums()
            matches.forEach { add(it, sums, isRough = step < ROUGH_STEPS) }
            lens = (lens + sums.lensStep()).coerceIn(NARROWEST, WIDEST)
            delayMs =
                (delayMs + sums.delayStep())
                    .coerceIn(PictureTurns.SHORTEST_DELAY_MS, PictureTurns.LONGEST_DELAY_MS)
        }
        val pointsPerPair = matches.sumOf { it.points.size }.toDouble() / matches.size
        return Solution(
            lens = lens,
            delayMs = delayMs,
            lensDeviationPerPx = sums.lensDeviation(pointsPerPair),
            delayDeviationPerPx = sums.delayDeviation(pointsPerPair),
        )
    }

    private fun startOnGrid() {
        var lowest = Double.POSITIVE_INFINITY
        for (lensStep in 0..GRID_LENS_STEPS) {
            for (delayStep in 0..GRID_DELAY_STEPS) {
                val tryLens = GRID_NARROWEST + lensStep * GRID_LENS_STEP
                val tryDelay = PictureTurns.SHORTEST_DELAY_MS + delayStep * GRID_DELAY_STEP_MS
                val cost = matches.sumOf { cost(it.misses(tryLens, tryDelay)) }
                if (cost < lowest) {
                    lowest = cost
                    lens = tryLens
                    delayMs = tryDelay
                }
            }
        }
    }

    private fun cost(misses: DoubleArray): Double {
        var sum = 0.0
        for (index in misses.indices step 2) {
            sum += min(misses[index] * misses[index] + misses[index + 1] * misses[index + 1], LARGEST_COST_PX2)
        }
        return sum
    }

    // One Gauss-Newton step: the slopes come from trying a slightly wider lens and a slightly longer delay. Rough steps
    // let every point pull a little. The later ones leave out points that miss by more than CUT_OFF_PX (Tukey weights).
    private fun add(
        match: PictureMatch,
        sums: Sums,
        isRough: Boolean,
    ) {
        val here = match.misses(lens, delayMs)
        val wider = match.misses(lens + LENS_NUDGE, delayMs)
        val longer = match.misses(lens, delayMs + DELAY_NUDGE_MS)
        for (point in match.points.indices) {
            val miss = hypot(here[2 * point], here[2 * point + 1])
            val weight = if (isRough) 1.0 / (1.0 + miss * miss) else tukey(miss)
            for (index in 2 * point..2 * point + 1) {
                val lensSlope = (wider[index] - here[index]) / LENS_NUDGE
                val delaySlope = (longer[index] - here[index]) / DELAY_NUDGE_MS
                sums.add(weight, lensSlope, delaySlope, here[index])
            }
        }
    }

    private fun tukey(miss: Double): Double {
        if (miss >= CUT_OFF_PX) return 0.0
        val inside = 1.0 - (miss / CUT_OFF_PX) * (miss / CUT_OFF_PX)
        return inside * inside
    }

    private companion object {
        const val NARROWEST = 36.0
        const val WIDEST = 104.0
        const val GRID_NARROWEST = 40.0
        const val GRID_LENS_STEP = 4.0
        const val GRID_LENS_STEPS = 15
        const val GRID_DELAY_STEP_MS = 30.0
        const val GRID_DELAY_STEPS = 8
        const val LARGEST_COST_PX2 = 9.0
        const val STEPS = 12
        const val ROUGH_STEPS = 3
        const val LENS_NUDGE = 0.2
        const val DELAY_NUDGE_MS = 2.0
        const val CUT_OFF_PX = 1.5
    }
}

private class Sums {
    private var lensLens = 0.0
    private var lensDelay = 0.0

    // Steady turning says nothing about the delay. This keeps the sums solvable then, and leaves the delay unclear.
    private var delayDelay = 1e-4
    private var lensMiss = 0.0
    private var delayMiss = 0.0

    fun add(
        weight: Double,
        lensSlope: Double,
        delaySlope: Double,
        miss: Double,
    ) {
        lensLens += weight * lensSlope * lensSlope
        lensDelay += weight * lensSlope * delaySlope
        delayDelay += weight * delaySlope * delaySlope
        lensMiss += weight * lensSlope * miss
        delayMiss += weight * delaySlope * miss
    }

    fun lensStep(): Double = if (isSolvable()) (lensDelay * delayMiss - delayDelay * lensMiss) / determinant() else 0.0

    fun delayStep(): Double = if (isSolvable()) (lensDelay * lensMiss - lensLens * delayMiss) / determinant() else 0.0

    // Points of one pair share the error of its turn, so each pair counts once however many points it has.
    fun lensDeviation(pointsPerPair: Double): Double = deviation(pointsPerPair * delayDelay)

    fun delayDeviation(pointsPerPair: Double): Double = deviation(pointsPerPair * lensLens)

    private fun deviation(numerator: Double): Double =
        if (isSolvable()) sqrt(numerator / determinant()) else Double.POSITIVE_INFINITY

    private fun determinant(): Double = lensLens * delayDelay - lensDelay * lensDelay

    private fun isSolvable(): Boolean = determinant() > 1e-12
}
