package com.dewijones.outdoorar.ar.walk

data class WalkBrowser(
    val hasWebXrAr: Boolean,
    val isApplePhone: Boolean,
    val hasCamera: Boolean,
    val hasMotionSensors: Boolean,
    val hasWebGl2: Boolean,
    val hasWasmSimd: Boolean,
) {
    val canUseWebXr: Boolean
        get() = hasWebXrAr && hasWebGl2

    val canRunEighthWall: Boolean
        get() = listOf(isApplePhone, hasCamera, hasMotionSensors, hasWebGl2, hasWasmSimd).all { it }
}

enum class WalkExperiment(val remembered: String?) {
    OFF(null),
    ON("on"),
    ;

    companion object {
        fun ofRemembered(value: String?): WalkExperiment = if (value == ON.remembered) ON else OFF

        fun of(isOn: Boolean): WalkExperiment = if (isOn) ON else OFF
    }
}

sealed interface WalkOffer {
    data object None : WalkOffer

    data object Browser : WalkOffer

    data class Experiment(val choice: WalkExperiment) : WalkOffer

    val source: WalkSource?
        get() =
            when (this) {
                is None -> null
                is Browser -> WalkSource.WebXr
                is Experiment ->
                    when (choice) {
                        WalkExperiment.OFF -> null
                        WalkExperiment.ON -> WalkSource.EighthWall
                    }
            }

    companion object {
        fun of(
            browser: WalkBrowser,
            choice: WalkExperiment,
        ): WalkOffer =
            when {
                browser.canUseWebXr -> Browser
                browser.canRunEighthWall -> Experiment(choice)
                else -> None
            }
    }
}
