package com.dewijones.outdoorar.ar.walk

enum class WalkProblem(val message: String) {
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
    ;

    companion object {
        fun of(errorName: String): WalkProblem =
            when (errorName) {
                "NotAllowedError" -> NOT_ALLOWED
                "SecurityError" -> BLOCKED
                "NotSupportedError" -> NOT_SUPPORTED
                "InvalidStateError" -> BUSY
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

sealed interface WalkPhase {
    sealed interface Tracked : WalkPhase

    data class Off(val message: String? = null) : WalkPhase

    data object Starting : WalkPhase

    data class FindingGround(
        val search: GroundSearch = GroundSearch(),
        val hint: GroundHint = GroundHint.POINT_AT_GROUND,
    ) : Tracked

    data class Walking(val ground: GroundLock) : Tracked

    data class TrackingLost(val before: Tracked) : WalkPhase

    data class Ending(val why: WalkEnding) : WalkPhase
}

sealed interface WalkAction {
    data object StartRequested : WalkAction

    data class StartRefused(val problem: WalkProblem) : WalkAction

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
            is WalkAction.StartRequested -> if (phase is WalkPhase.Off) WalkPhase.Starting else phase
            is WalkAction.StartRefused -> reduceRefused(phase, action.problem)
            is WalkAction.PoseFound -> reducePoseFound(phase)
            is WalkAction.PoseLost -> reducePoseLost(phase)
            is WalkAction.GroundSeen -> reduceGroundSeen(phase, action.sighting)
            is WalkAction.PlacedTooEarly ->
                if (phase is WalkPhase.FindingGround) phase.copy(hint = GroundHint.PLACE_AFTER_GROUND) else phase
            is WalkAction.FindGroundAgain,
            is WalkAction.SpaceMoved,
            -> reduceGroundUnknown(phase)
            is WalkAction.StopRequested ->
                if (phase is WalkPhase.Off || phase is WalkPhase.Ending) phase else WalkPhase.Ending(action.why)
            is WalkAction.SessionEnded -> reduceEnded(phase)
            is WalkAction.MessageSeen -> if (phase is WalkPhase.Off) WalkPhase.Off() else phase
        }

    private fun reduceRefused(
        phase: WalkPhase,
        problem: WalkProblem,
    ): WalkPhase =
        when (phase) {
            is WalkPhase.Starting -> WalkPhase.Off(problem.message)
            is WalkPhase.Ending -> WalkPhase.Off(phase.why.message)
            is WalkPhase.Off,
            is WalkPhase.Tracked,
            is WalkPhase.TrackingLost,
            -> phase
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
