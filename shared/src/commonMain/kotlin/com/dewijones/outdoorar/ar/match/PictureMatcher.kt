package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class MatchedPoint(
    val x: Double,
    val y: Double,
    val foundX: Double,
    val foundY: Double,
)

class PictureMatch(
    val turns: PictureTurns,
    val size: PixelSize,
    val points: List<MatchedPoint>,
)

enum class PairProblem(val label: String) {
    MOSTLY_GROUND("mostly-ground"),
    PLAIN("plain"),
    UNLIKE("unlike"),
    FEW_POINTS("few-points"),
}

sealed interface PairOutcome {
    data class Matched(val match: PictureMatch) : PairOutcome

    data class Refused(val problem: PairProblem) : PairOutcome
}

// Finds the same things in two pictures. A coarse look at the whole picture settles the lens angle to 2 degrees, and
// then small blocks are searched for near the place that this angle predicts.
internal class PictureMatcher(
    private val earlier: GreyPicture,
    private val later: GreyPicture,
    private val laterPose: UnitQuaternion,
    private val turns: PictureTurns,
    delayMs: Double,
) {
    private val turn = turns.forDelay(delayMs)

    fun match(): PairOutcome =
        when (val coarse = coarseAngle()) {
            is Coarse.Refused -> PairOutcome.Refused(coarse.problem)
            is Coarse.Found -> matchBlocks(coarse.longSideDegrees)
        }

    private fun coarseAngle(): Coarse {
        var hasEnoughAboveGround = false
        var best = Double.NaN
        var bestAngle = 0.0
        val samples = PictureSamples(later.half.size.width * later.half.size.height)
        var angle = NARROWEST_TRIED
        while (angle <= WIDEST_TRIED) {
            collectWholePicture(angle, samples)
            if (samples.count >= FEWEST_COARSE_SAMPLES) {
                hasEnoughAboveGround = true
                val likeness = samples.likeness(earlier.half, 0, 0)
                if (likeness > best || best.isNaN()) {
                    best = likeness
                    bestAngle = angle
                }
            }
            angle += COARSE_STEP
        }
        return when {
            !hasEnoughAboveGround -> Coarse.Refused(PairProblem.MOSTLY_GROUND)
            best.isNaN() -> Coarse.Refused(PairProblem.PLAIN)
            best < SMALLEST_COARSE_LIKENESS -> Coarse.Refused(PairProblem.UNLIKE)
            else -> Coarse.Found(bestAngle)
        }
    }

    private fun collectWholePicture(
        longSideDegrees: Double,
        samples: PictureSamples,
    ) {
        val picture = later.half
        val view = TurnedView(turn, picture.size, longSideDegrees)
        val horizon = Horizon(laterPose, picture.size, longSideDegrees)
        samples.clear()
        for (y in COARSE_MARGIN until picture.size.height - COARSE_MARGIN step COARSE_SPACING) {
            for (x in COARSE_MARGIN until picture.size.width - COARSE_MARGIN step COARSE_SPACING) {
                val column = x.toDouble()
                val row = y.toDouble()
                if (!horizon.isNearGround(column, row) && view.project(column, row) && view.isInside(picture.size)) {
                    samples.add(picture.level(x, y), view.x, view.y)
                }
            }
        }
    }

    private fun matchBlocks(longSideDegrees: Double): PairOutcome {
        val size = later.size
        val view = TurnedView(turn, size, longSideDegrees)
        val horizon = Horizon(laterPose, size, longSideDegrees)
        val search = BlockSearch(earlier, later, view)
        val points = pickCorners(later, view, horizon).mapNotNull { search.find(it.x, it.y) }
        return if (points.size < FEWEST_POINTS) {
            PairOutcome.Refused(PairProblem.FEW_POINTS)
        } else {
            PairOutcome.Matched(PictureMatch(turns, size, points))
        }
    }

    private fun pickCorners(
        picture: GreyPicture,
        view: TurnedView,
        horizon: Horizon,
    ): List<CornerCandidate> {
        val size = picture.size
        val scored = mutableListOf<CornerCandidate>()
        for (y in CORNER_MARGIN until size.height - CORNER_MARGIN step CORNER_STEP) {
            for (x in CORNER_MARGIN until size.width - CORNER_MARGIN step CORNER_STEP) {
                cornerAt(picture, view, horizon, x, y)?.let { scored += it }
            }
        }
        scored.sortByDescending { it.strength }
        val picked = mutableListOf<CornerCandidate>()
        for (candidate in scored) {
            if (picked.size >= MAX_CORNERS) break
            if (picked.all { spacedApart(it, candidate) }) picked += candidate
        }
        return picked
    }

    private fun cornerAt(
        picture: GreyPicture,
        view: TurnedView,
        horizon: Horizon,
        x: Int,
        y: Int,
    ): CornerCandidate? {
        val isUsable =
            !horizon.isNearGround(x.toDouble(), y.toDouble()) &&
                view.project(x.toDouble(), y.toDouble()) &&
                view.isInsideWithMargin(picture.size, CORNER_MARGIN)
        if (!isUsable) return null
        val strength = cornerStrength(picture, x, y)
        return if (strength >= MIN_CORNER_STRENGTH) CornerCandidate(x, y, strength) else null
    }

    // Smaller eigenvalue of the 2x2 image gradient structure tensor (Shi-Tomasi): strong on 2D corners, zero on
    // plain sky and straight 1D edges.
    private fun cornerStrength(
        picture: GreyPicture,
        centerX: Int,
        centerY: Int,
    ): Double {
        var gxx = 0.0
        var gyy = 0.0
        var gxy = 0.0
        for (dy in -CORNER_WINDOW..CORNER_WINDOW step 2) {
            val y = centerY + dy
            for (dx in -CORNER_WINDOW..CORNER_WINDOW step 2) {
                val x = centerX + dx
                val ix = picture.level(x + 1, y) - picture.level(x - 1, y)
                val iy = picture.level(x, y + 1) - picture.level(x, y - 1)
                gxx += ix * ix
                gyy += iy * iy
                gxy += ix * iy
            }
        }
        val trace = gxx + gyy
        val diff = gxx - gyy
        return 0.5 * (trace - sqrt(diff * diff + 4.0 * gxy * gxy))
    }

    private fun spacedApart(
        first: CornerCandidate,
        second: CornerCandidate,
    ): Boolean {
        val dx = first.x - second.x
        val dy = first.y - second.y
        return dx * dx + dy * dy >= MIN_CORNER_SPACING_SQ
    }

    private fun TurnedView.isInside(size: PixelSize): Boolean =
        x >= 0.0 && y >= 0.0 && x < size.width - 1 && y < size.height - 1

    private fun TurnedView.isInsideWithMargin(
        size: PixelSize,
        margin: Int,
    ): Boolean = x >= margin && y >= margin && x < size.width - margin && y < size.height - margin

    private class CornerCandidate(
        val x: Int,
        val y: Int,
        val strength: Double,
    )

    private sealed interface Coarse {
        class Found(val longSideDegrees: Double) : Coarse

        class Refused(val problem: PairProblem) : Coarse
    }

    private companion object {
        const val NARROWEST_TRIED = 36.0
        const val WIDEST_TRIED = 104.0
        const val COARSE_STEP = 2.0
        const val COARSE_MARGIN = 2
        const val COARSE_SPACING = 3
        const val FEWEST_COARSE_SAMPLES = 60
        const val SMALLEST_COARSE_LIKENESS = 0.5
        const val CORNER_MARGIN = 7
        const val CORNER_STEP = 3
        const val CORNER_WINDOW = 4
        const val MIN_CORNER_STRENGTH = 120.0
        const val MIN_CORNER_SPACING_SQ = 100
        const val MAX_CORNERS = 24
        const val FEWEST_POINTS = 5
    }
}

// The ground right in front of the person is so near that a small step moves it, so it is left out.
private class Horizon(
    pose: UnitQuaternion,
    size: PixelSize,
    longSideDegrees: Double,
) {
    private val worldFromCamera = RotationRows(pose)
    private val focal = max(size.width, size.height) / (2.0 * tan(radians(longSideDegrees) / 2.0))
    private val middleX = (size.width - 1) / 2.0
    private val middleY = (size.height - 1) / 2.0

    fun isNearGround(
        x: Double,
        y: Double,
    ): Boolean {
        val rayX = (x - middleX) / focal
        val rayY = (middleY - y) / focal
        return worldFromCamera.y(rayX, rayY) < LOWEST_USED * sqrt(rayX * rayX + rayY * rayY + 1.0)
    }

    private companion object {
        val LOWEST_USED = sin(radians(-10.0))
    }
}

private class BlockSearch(
    private val earlier: GreyPicture,
    private val later: GreyPicture,
    private val view: TurnedView,
) {
    private val samples = PictureSamples(BLOCK * BLOCK)
    private val likeness = DoubleArray(SIDE * SIDE)

    fun find(
        middleX: Int,
        middleY: Int,
    ): MatchedPoint? {
        collect(middleX, middleY)
        if (samples.count < FEWEST_SAMPLES) return null
        for (index in likeness.indices) {
            likeness[index] = samples.likeness(earlier, index % SIDE - REACH, index / SIDE - REACH)
        }
        val best = likeness.indices.filter { !likeness[it].isNaN() }.maxByOrNull { likeness[it] } ?: return null
        val column = best % SIDE
        val row = best / SIDE
        val isAtTheEdge = column == 0 || row == 0 || column == SIDE - 1 || row == SIDE - 1
        if (likeness[best] < SMALLEST_LIKENESS || isAtTheEdge) return null
        val across = Peak(likeness[best - 1], likeness[best], likeness[best + 1])
        val down = Peak(likeness[best - SIDE], likeness[best], likeness[best + SIDE])
        // A block on a straight edge looks the same all along it, so its peak is flat one way and says nothing there.
        val isSharp = across.sharpness >= SMALLEST_SHARPNESS && down.sharpness >= SMALLEST_SHARPNESS
        if (!isSharp || !view.project(middleX.toDouble(), middleY.toDouble())) return null
        return MatchedPoint(
            x = middleX.toDouble(),
            y = middleY.toDouble(),
            foundX = view.x + column - REACH + across.offset,
            foundY = view.y + row - REACH + down.offset,
        )
    }

    private fun collect(
        middleX: Int,
        middleY: Int,
    ) {
        samples.clear()
        for (y in middleY - BLOCK / 2 + 1 until middleY + BLOCK / 2 step 2) {
            for (x in middleX - BLOCK / 2 + 1 until middleX + BLOCK / 2 step 2) {
                val isInside = x >= 0 && y >= 0 && x < later.size.width && y < later.size.height
                if (isInside && view.project(x.toDouble(), y.toDouble())) {
                    samples.add(later.level(x, y), view.x, view.y)
                }
            }
        }
    }

    // A parabola through the best place and its two neighbours puts the peak between whole pixels.
    private class Peak(
        before: Double,
        at: Double,
        after: Double,
    ) {
        val sharpness = 2.0 * at - before - after
        val offset = if (sharpness > 0.0) (0.5 * (after - before) / sharpness).coerceIn(-0.5, 0.5) else 0.0
    }

    private companion object {
        const val BLOCK = 14
        const val REACH = 5
        const val SIDE = 2 * REACH + 1
        const val FEWEST_SAMPLES = 30
        const val SMALLEST_LIKENESS = 0.72
        const val SMALLEST_SHARPNESS = 0.01
    }
}

private class PictureSamples(capacity: Int) {
    private val levels = DoubleArray(capacity)
    private val placesX = DoubleArray(capacity)
    private val placesY = DoubleArray(capacity)

    var count = 0
        private set

    fun clear() {
        count = 0
    }

    fun add(
        level: Double,
        x: Double,
        y: Double,
    ) {
        levels[count] = level
        placesX[count] = x
        placesY[count] = y
        count++
    }

    // Normalised cross-correlation: 1 for the same thing whatever its brightness and contrast, about 0 for unrelated
    // things. NaN when too little of it is in the picture, or when there is nothing to see in it.
    fun likeness(
        picture: GreyPicture,
        offsetX: Int,
        offsetY: Int,
    ): Double {
        var used = 0
        var sum = 0.0
        var otherSum = 0.0
        var squares = 0.0
        var otherSquares = 0.0
        var products = 0.0
        for (index in 0 until count) {
            val other = picture.levelBetween(placesX[index] + offsetX, placesY[index] + offsetY)
            if (!other.isNaN()) {
                val level = levels[index]
                used++
                sum += level
                otherSum += other
                squares += level * level
                otherSquares += other * other
                products += level * other
            }
        }
        if (used < count * SMALLEST_SHARE_INSIDE) return Double.NaN
        val spread = squares - sum * sum / used
        val otherSpread = otherSquares - otherSum * otherSum / used
        val hasNothingToSee = spread < used * SMALLEST_DEVIATION * SMALLEST_DEVIATION || abs(otherSpread) < 1e-6
        return if (hasNothingToSee) Double.NaN else (products - sum * otherSum / used) / sqrt(spread * otherSpread)
    }

    private companion object {
        const val SMALLEST_SHARE_INSIDE = 0.6
        const val SMALLEST_DEVIATION = 3.0
    }
}
