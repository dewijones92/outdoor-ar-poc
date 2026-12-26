package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.state.ControlDeckMode

enum class SphereTurn(val step: Degrees) {
    LEFT(Degrees(-2f)),
    RIGHT(Degrees(2f)),
}

sealed interface SpherePictureAction {
    sealed interface Viewing : SpherePictureAction

    sealed interface Adjustment : SpherePictureAction

    sealed interface Storage : SpherePictureAction

    data class OpenBuiltIn(val picture: BuiltInSpherePicture) : Viewing

    data class OpenFile(val bytes: Double) : Viewing

    data object OpenKept : Viewing

    data class Measured(
        val request: Int,
        val size: PixelSize?,
        val deviceMaxSide: Int,
    ) : Viewing

    data class Opened(
        val request: Int,
        val facing: Degrees,
    ) : Viewing

    data class Failed(
        val request: Int,
        val problem: SpherePictureProblem,
    ) : Viewing

    data object Vanished : Viewing

    data object Remove : Viewing

    data object ProblemSeen : Viewing

    data class SetOpacity(val opacity: Opacity) : Adjustment

    data class Turn(val direction: SphereTurn) : Adjustment

    data class PutMiddle(val facing: Degrees) : Adjustment

    data class SetControls(val mode: ControlDeckMode) : Adjustment

    data object DirectionLost : Adjustment

    data class KeptFound(val opacity: Opacity) : Storage

    data class KeepFinished(
        val request: Int,
        val worked: Boolean,
    ) : Storage

    data object ForgetKept : Storage

    data class ForgetFinished(val worked: Boolean) : Storage
}

object SpherePictureReducer {
    fun reduce(
        state: SpherePictureState,
        action: SpherePictureAction,
    ): SpherePictureState =
        when (action) {
            is SpherePictureAction.Viewing -> state.viewed(action)
            is SpherePictureAction.Adjustment -> state.adjusted(action)
            is SpherePictureAction.Storage -> state.stored(action)
        }

    private fun SpherePictureState.viewed(action: SpherePictureAction.Viewing): SpherePictureState =
        when (action) {
            is SpherePictureAction.OpenBuiltIn ->
                opening(SpherePictureSource.BuiltIn(action.picture), opacityOnScreen())
            is SpherePictureAction.OpenFile ->
                SpherePictureRules.fileProblem(action.bytes)?.let { stoppedBy(it) }
                    ?: opening(SpherePictureSource.JustPicked, opacityOnScreen())
            is SpherePictureAction.OpenKept ->
                (keeping as? SpherePictureKeeping.Kept)?.let { opening(SpherePictureSource.FromLastTime, it.opacity) }
                    ?: stoppedBy(SpherePictureProblem.KeptGone)
            is SpherePictureAction.Measured -> measured(action)
            is SpherePictureAction.Opened -> opened(action)
            is SpherePictureAction.Failed -> failed(action)
            is SpherePictureAction.Vanished -> vanished()
            is SpherePictureAction.Remove -> removed()
            is SpherePictureAction.ProblemSeen -> copy(problem = null)
        }

    private fun SpherePictureState.opacityOnScreen(): Opacity = phase.resting?.opacity ?: Opacity.DEFAULT

    private fun SpherePictureState.opening(
        source: SpherePictureSource,
        opacity: Opacity,
    ): SpherePictureState {
        val request = requests + 1
        return copy(
            phase =
                SpherePicturePhase.Opening(
                    request = request,
                    source = source,
                    opacity = opacity,
                    before = phase.resting,
                ),
            problem = null,
            requests = request,
        )
    }

    private fun SpherePictureState.stoppedBy(problem: SpherePictureProblem): SpherePictureState =
        copy(phase = phase.resting ?: SpherePicturePhase.Off, problem = problem)

    private fun SpherePictureState.openingFor(request: Int): SpherePicturePhase.Opening? =
        (phase as? SpherePicturePhase.Opening)?.takeIf { it.request == request }

    private fun SpherePictureState.measured(action: SpherePictureAction.Measured): SpherePictureState {
        val opening = openingFor(action.request) ?: return this
        return when (val verdict = SpherePictureRules.judge(action.size, action.deviceMaxSide)) {
            is SpherePictureVerdict.Usable -> copy(phase = opening.copy(measured = verdict.picture))
            is SpherePictureVerdict.Refused -> stoppedBy(verdict.problem)
        }
    }

    private fun SpherePictureState.opened(action: SpherePictureAction.Opened): SpherePictureState {
        val opening = openingFor(action.request) ?: return this
        val picture = opening.measured ?: return this
        val showing =
            SpherePicturePhase.Showing(
                source = opening.source,
                picture = picture,
                opacity = opening.opacity,
                middle = SphereMiddle.Guessed(opening.source.middleWhenFacing(action.facing)),
            )
        return copy(
            phase = showing,
            keeping =
                if (opening.source is SpherePictureSource.JustPicked) {
                    SpherePictureKeeping.Keeping(opening.request, opening.opacity, olderCopy = keeping.mayBeStored)
                } else {
                    keeping
                },
        )
    }

    private fun SpherePictureSource.middleWhenFacing(facing: Degrees): Degrees = (facing - front).normalizedSigned()

    private fun SpherePictureState.failed(action: SpherePictureAction.Failed): SpherePictureState {
        openingFor(action.request) ?: return this
        return when (action.problem) {
            is SpherePictureProblem.CannotShow -> copy(phase = SpherePicturePhase.Off, problem = action.problem)
            is SpherePictureProblem.KeptGone ->
                stoppedBy(action.problem).copy(keeping = SpherePictureKeeping.NothingKept)
            is SpherePictureProblem.WrongShape,
            is SpherePictureProblem.TooBig,
            is SpherePictureProblem.Unreadable,
            is SpherePictureProblem.NotFetched,
            is SpherePictureProblem.NotDeleted,
            -> stoppedBy(action.problem)
        }
    }

    private fun SpherePictureState.vanished(): SpherePictureState =
        when (phase) {
            is SpherePicturePhase.Opening -> copy(phase = phase.copy(before = null))
            is SpherePicturePhase.Showing ->
                copy(phase = SpherePicturePhase.Off, problem = SpherePictureProblem.CannotShow)
            is SpherePicturePhase.Off -> this
        }

    private fun SpherePictureState.removed(): SpherePictureState =
        copy(
            phase = SpherePicturePhase.Off,
            keeping = if (showsChosen) forgetting() else keeping,
            problem = null,
        )

    private fun SpherePictureState.adjusted(action: SpherePictureAction.Adjustment): SpherePictureState {
        val showing = phase.resting ?: return this
        val next =
            when (action) {
                is SpherePictureAction.SetOpacity -> showing.copy(opacity = action.opacity)
                is SpherePictureAction.Turn ->
                    showing.copy(middle = showing.middle.turnedBy(action.direction.step))
                is SpherePictureAction.PutMiddle ->
                    showing.copy(middle = SphereMiddle.PutByPerson(showing.source.middleWhenFacing(action.facing)))
                is SpherePictureAction.SetControls -> showing.copy(controls = action.mode)
                is SpherePictureAction.DirectionLost ->
                    showing.copy(middle = SphereMiddle.Guessed(showing.middle.azimuth))
            }
        return copy(
            phase =
                when (phase) {
                    is SpherePicturePhase.Opening -> phase.copy(before = next)
                    is SpherePicturePhase.Showing,
                    is SpherePicturePhase.Off,
                    -> next
                },
            keeping = if (showsChosen) keepingWith(next.opacity) else keeping,
        )
    }

    private fun SpherePictureState.keepingWith(opacity: Opacity): SpherePictureKeeping =
        when (keeping) {
            is SpherePictureKeeping.Keeping -> keeping.copy(opacity = opacity)
            is SpherePictureKeeping.Kept -> SpherePictureKeeping.Kept(opacity)
            is SpherePictureKeeping.Forgetting,
            is SpherePictureKeeping.NothingKept,
            is SpherePictureKeeping.RefusedByBrowser,
            -> keeping
        }

    private fun SpherePictureState.stored(action: SpherePictureAction.Storage): SpherePictureState =
        when (action) {
            is SpherePictureAction.KeptFound ->
                if (keeping is SpherePictureKeeping.NothingKept) {
                    copy(keeping = SpherePictureKeeping.Kept(action.opacity))
                } else {
                    this
                }
            is SpherePictureAction.KeepFinished -> keepFinished(action)
            is SpherePictureAction.ForgetKept -> copy(keeping = forgetting(), problem = null)
            is SpherePictureAction.ForgetFinished -> forgetFinished(action.worked)
        }

    private fun SpherePictureState.keepFinished(action: SpherePictureAction.KeepFinished): SpherePictureState {
        val waiting = keeping as? SpherePictureKeeping.Keeping ?: return this
        if (waiting.request != action.request) return this
        return copy(
            keeping =
                if (action.worked) {
                    SpherePictureKeeping.Kept(waiting.opacity)
                } else {
                    SpherePictureKeeping.RefusedByBrowser(waiting.olderCopy)
                },
        )
    }

    private fun SpherePictureState.forgetting(): SpherePictureKeeping =
        keeping.mayBeStored?.let(SpherePictureKeeping::Forgetting) ?: SpherePictureKeeping.NothingKept

    private fun SpherePictureState.forgetFinished(worked: Boolean): SpherePictureState {
        val forgetting = keeping as? SpherePictureKeeping.Forgetting ?: return this
        return if (worked) {
            copy(keeping = SpherePictureKeeping.NothingKept)
        } else {
            copy(
                keeping = forgetting.remaining,
                problem = SpherePictureProblem.NotDeleted,
            )
        }
    }
}
