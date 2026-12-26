package com.dewijones.outdoorar.ar.walk

object WalkText {
    const val START = "Walk around"
    const val STOP = "Stop walking"
    const val GROUND_AGAIN = "Find the ground again"
    const val VIDEO_PAUSED = "The camera's picture is not recorded while you walk around."

    fun nameOf(phase: WalkPhase): String =
        when (phase) {
            is WalkPhase.Off -> "off"
            is WalkPhase.Starting -> "starting"
            is WalkPhase.FindingGround -> "finding-ground"
            is WalkPhase.Walking -> "walking"
            is WalkPhase.TrackingLost -> "tracking-lost"
            is WalkPhase.Ending -> "ending"
        }

    fun messageFor(phase: WalkPhase): String? =
        when (phase) {
            is WalkPhase.Off -> phase.message
            is WalkPhase.Starting -> "Starting walk-around AR. Hold the phone up and move it slowly."
            is WalkPhase.FindingGround -> hint(phase.hint)
            is WalkPhase.Walking -> "The ground is found. Objects stay where they are while you walk."
            is WalkPhase.TrackingLost ->
                "The phone has lost its place. Move it slowly, and point it at something with plenty of detail."
            is WalkPhase.Ending -> "Stopping walk-around AR."
        }

    private fun hint(hint: GroundHint): String =
        when (hint) {
            GroundHint.POINT_AT_GROUND -> "Move the phone slowly and point it at the ground."
            GroundHint.PLACE_AFTER_GROUND ->
                "Nothing was placed, because the ground has to be found first. Move the phone slowly and point it at " +
                    "the ground."
        }
}
