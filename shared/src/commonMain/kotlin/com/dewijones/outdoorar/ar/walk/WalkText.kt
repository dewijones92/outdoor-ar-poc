package com.dewijones.outdoorar.ar.walk

object WalkText {
    const val START = "Walk around"
    const val STOP = "Stop walking"
    const val GROUND_AGAIN = "Find the ground again"
    const val START_AGAIN = "Start again"
    const val VIDEO_PAUSED = "The camera's picture is not recorded while you walk around."
    private const val TRY_AGAIN = "Try again"

    fun startLabel(phase: WalkPhase): String = if (phase is WalkPhase.Off && phase.offersRetry) TRY_AGAIN else START

    fun nameOf(phase: WalkPhase): String =
        when (phase) {
            is WalkPhase.Off -> "off"
            is WalkPhase.Starting -> "starting"
            is WalkPhase.FindingGround -> "finding-ground"
            is WalkPhase.Walking -> "walking"
            is WalkPhase.TrackingLost -> "tracking-lost"
            is WalkPhase.Ending -> "ending"
        }

    fun messageFor(
        phase: WalkPhase,
        source: WalkSource,
    ): String? =
        when (phase) {
            is WalkPhase.Off -> phase.message
            is WalkPhase.Starting -> starting(phase.step, source)
            is WalkPhase.FindingGround -> hint(phase.hint)
            is WalkPhase.Walking -> "The ground is found. Objects stay where they are while you walk."
            is WalkPhase.TrackingLost -> lost(source)
            is WalkPhase.Ending -> "Stopping walk-around AR."
        }

    private fun starting(
        step: WalkStartStep,
        source: WalkSource,
    ): String =
        when (step) {
            is WalkStartStep.Downloading ->
                "Getting the walk-around part: ${step.percent}%. Keep this page open. ${WalkExperimentText.POWERED_BY}"
            is WalkStartStep.Opening ->
                when (source) {
                    is WalkSource.WebXr -> "Starting walk-around AR. Hold the phone up and move it slowly."
                    is WalkSource.EighthWall ->
                        "Starting walk-around AR. Point the phone at the ground ahead and move it slowly from side " +
                            "to side. ${WalkExperimentText.POWERED_BY}"
                }
        }

    private fun lost(source: WalkSource): String {
        val advice = "The phone has lost its place. Move it slowly, and point it at something with plenty of detail."
        return if (source.restartsItself) "$advice If that doesn't help, tap $START_AGAIN." else advice
    }

    private fun hint(hint: GroundHint): String =
        when (hint) {
            GroundHint.POINT_AT_GROUND -> "Move the phone slowly and point it at the ground."
            GroundHint.PLACE_AFTER_GROUND ->
                "Nothing was placed, because the ground has to be found first. Move the phone slowly and point it at " +
                    "the ground."
        }
}
