package com.dewijones.outdoorar.ar.walk

enum class WalkProblem(
    val message: String,
    val offersRetry: Boolean = false,
) {
    NOT_ALLOWED(
        "Walk-around AR wasn't allowed, so you're looking around instead. To allow it, open the site settings (the " +
            "icon next to the address).",
    ),
    BLOCKED("The browser blocked walk-around AR this time. Tap Walk around to try again."),
    NOT_SUPPORTED(
        "Walk-around AR couldn't start. Check that this site may use the camera and AR, and that Google Play " +
            "Services for AR is up to date. You can still look around.",
    ),
    BUSY("Walk-around AR is still busy from last time. Wait a moment, then tap Walk around again."),
    BROKEN("Walk-around AR couldn't start. You can still look around, or tap Walk around to try again."),
    ENGINE_NOT_DOWNLOADED(
        "The walk-around part couldn't be downloaded. Check that you have internet, then tap Try again. You can " +
            "still look around.",
        offersRetry = true,
    ),
    ENGINE_CAMERA(
        "Walk-around AR couldn't open the camera. Allow the camera for this website and close other apps that use " +
            "it, then tap Try again. You can still look around.",
        offersRetry = true,
    ),
    ENGINE_MOTION(
        "Walk-around AR needs the motion sensors. Close this page, open it again, tap Start and choose Allow. Until " +
            "then you can look around by dragging.",
    ),
    ENGINE_BROKEN(
        "Walk-around AR stopped working. You can still look around, or tap Try again.",
        offersRetry = true,
    ),
    ;

    companion object {
        const val NOT_DOWNLOADED_NAME = "EngineNotDownloaded"
        const val CAMERA_NAME = "EngineCamera"
        const val MOTION_NAME = "EngineMotion"
        const val ENGINE_NAME = "EngineBroken"

        fun of(errorName: String): WalkProblem =
            when (errorName) {
                "NotAllowedError" -> NOT_ALLOWED
                "SecurityError" -> BLOCKED
                "NotSupportedError" -> NOT_SUPPORTED
                "InvalidStateError" -> BUSY
                NOT_DOWNLOADED_NAME -> ENGINE_NOT_DOWNLOADED
                CAMERA_NAME -> ENGINE_CAMERA
                MOTION_NAME -> ENGINE_MOTION
                ENGINE_NAME -> ENGINE_BROKEN
                else -> BROKEN
            }
    }
}

enum class WalkEnding(val message: String?) {
    ASKED(null),
    OTHER_APP(
        "Walk-around AR has stopped, because the phone can't show anything else on top of it. Tap Walk around to go " +
            "back to it.",
    ),
    INTERRUPTED("Walk-around AR has stopped. You're looking around again. Tap Walk around to go back to it."),
}

enum class GroundHint {
    POINT_AT_GROUND,
    PLACE_AFTER_GROUND,
}

sealed interface WalkStartStep {
    data class Downloading(val percent: Int) : WalkStartStep {
        companion object {
            private const val WHOLE = 100

            fun of(
                doneBytes: Double,
                allBytes: Double,
            ): Downloading {
                if (allBytes <= 0.0) return Downloading(0)
                return Downloading((doneBytes / allBytes * WHOLE).toInt().coerceIn(0, WHOLE))
            }
        }
    }

    data object Opening : WalkStartStep
}

sealed interface WalkPhase {
    sealed interface Tracked : WalkPhase

    data class Off(
        val message: String? = null,
        val offersRetry: Boolean = false,
    ) : WalkPhase

    data class Starting(val step: WalkStartStep = WalkStartStep.Opening) : WalkPhase

    data class FindingGround(
        val search: GroundSearch = GroundSearch(),
        val hint: GroundHint = GroundHint.POINT_AT_GROUND,
    ) : Tracked

    data class Walking(val ground: GroundLock) : Tracked

    data class TrackingLost(val before: Tracked) : WalkPhase

    data class Ending(val why: WalkEnding) : WalkPhase
}

sealed interface WalkAction {
    data class StartRequested(val source: WalkSource) : WalkAction

    data class StepReached(val step: WalkStartStep) : WalkAction

    data class Failed(val problem: WalkProblem) : WalkAction

    data object PoseFound : WalkAction

    data object PoseLost : WalkAction

    data class GroundSeen(val sighting: GroundSighting) : WalkAction

    data object PlacedTooEarly : WalkAction

    data object FindGroundAgain : WalkAction

    data object SpaceMoved : WalkAction

    data class StopRequested(val why: WalkEnding) : WalkAction

    data object SessionEnded : WalkAction

    data object MessageSeen : WalkAction
}

object WalkReducer {
    fun reduce(
        phase: WalkPhase,
        action: WalkAction,
    ): WalkPhase =
        when (action) {
            is WalkAction.StartRequested -> if (phase is WalkPhase.Off) WalkPhase.Starting() else phase
            is WalkAction.StepReached -> if (phase is WalkPhase.Starting) WalkPhase.Starting(action.step) else phase
            is WalkAction.Failed -> reduceFailed(phase, action.problem)
            is WalkAction.PoseFound -> reducePoseFound(phase)
            is WalkAction.PoseLost -> reducePoseLost(phase)
            is WalkAction.GroundSeen -> reduceGroundSeen(phase, action.sighting)
            is WalkAction.PlacedTooEarly ->
                if (phase is WalkPhase.FindingGround) phase.copy(hint = GroundHint.PLACE_AFTER_GROUND) else phase
            is WalkAction.FindGroundAgain,
            is WalkAction.SpaceMoved,
            -> reduceGroundUnknown(phase)
            is WalkAction.StopRequested -> reduceStop(phase, action.why)
            is WalkAction.SessionEnded -> reduceEnded(phase)
            is WalkAction.MessageSeen -> if (phase is WalkPhase.Off) WalkPhase.Off() else phase
        }

    private fun reduceStop(
        phase: WalkPhase,
        why: WalkEnding,
    ): WalkPhase = if (phase is WalkPhase.Off || phase is WalkPhase.Ending) phase else WalkPhase.Ending(why)

    private fun reduceFailed(
        phase: WalkPhase,
        problem: WalkProblem,
    ): WalkPhase =
        when (phase) {
            is WalkPhase.Starting,
            is WalkPhase.Tracked,
            is WalkPhase.TrackingLost,
            -> WalkPhase.Off(problem.message, problem.offersRetry)
            is WalkPhase.Ending -> WalkPhase.Off(phase.why.message)
            is WalkPhase.Off -> phase
        }

    private fun reducePoseFound(phase: WalkPhase): WalkPhase =
        when (phase) {
            is WalkPhase.Starting -> WalkPhase.FindingGround()
            is WalkPhase.TrackingLost -> phase.before
            is WalkPhase.Off,
            is WalkPhase.Tracked,
            is WalkPhase.Ending,
            -> phase
        }

    private fun reduceGroundSeen(
        phase: WalkPhase,
        sighting: GroundSighting,
    ): WalkPhase {
        if (phase !is WalkPhase.FindingGround) return phase
        val search = phase.search.with(sighting)
        return search.lock?.let { WalkPhase.Walking(it) } ?: phase.copy(search = search)
    }

    private fun reduceGroundUnknown(phase: WalkPhase): WalkPhase =
        when (phase) {
            is WalkPhase.Tracked -> WalkPhase.FindingGround()
            is WalkPhase.TrackingLost -> WalkPhase.TrackingLost(WalkPhase.FindingGround())
            is WalkPhase.Off,
            is WalkPhase.Starting,
            is WalkPhase.Ending,
            -> phase
        }

    private fun reduceEnded(phase: WalkPhase): WalkPhase =
        when (phase) {
            is WalkPhase.Off -> phase
            is WalkPhase.Ending -> WalkPhase.Off(phase.why.message)
            is WalkPhase.Starting,
            is WalkPhase.Tracked,
            is WalkPhase.TrackingLost,
            -> WalkPhase.Off(WalkEnding.INTERRUPTED.message)
        }

    private fun reducePoseLost(phase: WalkPhase): WalkPhase =
        when (phase) {
            is WalkPhase.FindingGround -> WalkPhase.TrackingLost(phase.copy(search = GroundSearch()))
            is WalkPhase.Walking -> WalkPhase.TrackingLost(phase)
            is WalkPhase.Off,
            is WalkPhase.Starting,
            is WalkPhase.TrackingLost,
            is WalkPhase.Ending,
            -> phase
        }
}
