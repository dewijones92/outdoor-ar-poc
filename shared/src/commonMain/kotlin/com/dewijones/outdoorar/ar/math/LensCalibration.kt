package com.dewijones.outdoorar.ar.math

import kotlin.math.atan2

data class SightedPoint(
    val orientation: DisplayAlignedRotation,
    val point: ViewportPoint,
    val picture: PixelSize?,
) {
    fun rayFor(longSideAngle: Degrees): Vec3 {
        val focal = PictureLens.focalPx(longSideAngle, picture, PixelSize(point.widthPx, point.heightPx))
        val direction =
            Vec3(
                x = (point.xPx - point.widthPx / 2f) / focal,
                y = (point.heightPx / 2f - point.yPx) / focal,
                z = -1f,
            )
        return orientation.quaternion.rotate(direction)
    }
}

enum class LensProblem {
    TURN_TOO_SMALL,
    TAPS_DO_NOT_FIT,
}

sealed interface LensSolution {
    data class Measured(val fov: LongSideFov) : LensSolution

    data class Refused(val problem: LensProblem) : LensSolution
}

object LensSolver {
    private val SMALLEST_TURN = Degrees(10f)
    private val LARGEST_MISMATCH = Degrees(1.5f)
    private const val NARROWEST_TRIED = 30f
    private const val WIDEST_TRIED = 110f
    private const val COARSE_STEP = 0.5f
    private const val REFINEMENTS = 24

    fun solve(
        first: SightedPoint,
        second: SightedPoint,
    ): LensSolution {
        val forward = UnitVec3.FORWARD_NEG_Z.toVec3()
        val turn =
            angleBetween(first.orientation.quaternion.rotate(forward), second.orientation.quaternion.rotate(forward))
        if (turn < SMALLEST_TURN) return LensSolution.Refused(LensProblem.TURN_TOO_SMALL)

        val best = bestAngle { angle -> angleBetween(first.rayFor(angle), second.rayFor(angle)) }
        val mismatch = angleBetween(first.rayFor(best), second.rayFor(best))
        val fov = LongSideFov.ofOrNull(best)
        return if (fov == null || mismatch > LARGEST_MISMATCH) {
            LensSolution.Refused(LensProblem.TAPS_DO_NOT_FIT)
        } else {
            LensSolution.Measured(fov)
        }
    }

    private fun bestAngle(mismatch: (Degrees) -> Degrees): Degrees {
        val steps = ((WIDEST_TRIED - NARROWEST_TRIED) / COARSE_STEP).toInt()
        val coarse =
            (0..steps)
                .map { Degrees(NARROWEST_TRIED + it * COARSE_STEP) }
                .minBy { mismatch(it).value }
        var low = coarse - Degrees(COARSE_STEP)
        var high = coarse + Degrees(COARSE_STEP)
        repeat(REFINEMENTS) {
            val third = (high - low) * (1f / 3f)
            if (mismatch(low + third) <= mismatch(high - third)) high -= third else low += third
        }
        return (low + high) * 0.5f
    }

    private fun angleBetween(
        a: Vec3,
        b: Vec3,
    ): Degrees = Radians(atan2(a.cross(b).length(), a.dot(b))).toDegrees()
}

sealed interface LensSetup {
    val prompt: String?

    data object Off : LensSetup {
        override val prompt: String? = null
    }

    data class AwaitingFirstTap(val problem: LensProblem? = null) : LensSetup {
        override val prompt: String
            get() = if (problem == null) FIRST_TAP else "$TAPS_DO_NOT_FIT $FIRST_TAP"
    }

    data class AwaitingSecondTap(
        val first: SightedPoint,
        val problem: LensProblem? = null,
    ) : LensSetup {
        override val prompt: String
            get() = if (problem == null) SECOND_TAP else "$TURN_TOO_SMALL $SECOND_TAP"
    }

    data class Done(val fov: LongSideFov) : LensSetup {
        override val prompt: String? = null
    }

    val isActive: Boolean
        get() = this is AwaitingFirstTap || this is AwaitingSecondTap

    fun tapped(sighted: SightedPoint): LensSetup =
        when (this) {
            is Off,
            is Done,
            -> this
            is AwaitingFirstTap -> AwaitingSecondTap(sighted)
            is AwaitingSecondTap ->
                when (val solution = LensSolver.solve(first, sighted)) {
                    is LensSolution.Measured -> Done(solution.fov)
                    is LensSolution.Refused ->
                        when (solution.problem) {
                            LensProblem.TURN_TOO_SMALL -> copy(problem = solution.problem)
                            LensProblem.TAPS_DO_NOT_FIT -> AwaitingFirstTap(solution.problem)
                        }
                }
        }

    companion object {
        const val FIRST_TAP =
            "Point the phone at something small and far away, such as a chimney. Hold still and tap it."
        const val SECOND_TAP =
            "Now turn slowly until the same thing is near the edge of the screen. Hold still and tap it again."
        const val TURN_TOO_SMALL = "That was too small a turn."
        const val TAPS_DO_NOT_FIT = "Those two taps don't fit together, so nothing was changed. Try again."
        const val MEASURED = "Camera view matched. Objects should now keep their place better at the edges."
        const val RESET = "Back to the standard camera view."
    }
}
