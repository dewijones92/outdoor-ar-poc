package com.dewijones.outdoorar.ar.walk

sealed interface RealThings {
    val mayHideObjects: Boolean

    data class NotMeasured(override val mayHideObjects: Boolean = true) : RealThings

    data class Measured(override val mayHideObjects: Boolean) : RealThings

    val hideObjects: Boolean
        get() = this is Measured && mayHideObjects

    val shouldBeMeasured: Boolean
        get() = this is NotMeasured || mayHideObjects
}

enum class RealThingsAction {
    WALK_STARTED,
    DEPTH_SEEN,
    SWITCHED,
}

object RealThingsReducer {
    fun reduce(
        state: RealThings,
        action: RealThingsAction,
    ): RealThings =
        when (action) {
            RealThingsAction.WALK_STARTED -> RealThings.NotMeasured(state.mayHideObjects)
            RealThingsAction.DEPTH_SEEN -> RealThings.Measured(state.mayHideObjects)
            RealThingsAction.SWITCHED ->
                when (state) {
                    is RealThings.NotMeasured -> state
                    is RealThings.Measured -> RealThings.Measured(!state.mayHideObjects)
                }
        }
}

object RealThingsText {
    private const val ON = "Hide behind real things: on"
    private const val OFF = "Hide behind real things: off"

    fun switchLabel(state: RealThings): String = if (state.mayHideObjects) ON else OFF
}
