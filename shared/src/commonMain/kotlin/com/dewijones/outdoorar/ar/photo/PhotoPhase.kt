package com.dewijones.outdoorar.ar.photo

enum class PhotoSending(
    val id: String,
    val message: String,
) {
    SHARED("shared", "Shared."),
    CANCELLED("cancelled", "Not shared."),
    SAVED("saved", PhotoText.SAVED),
    SAVED_INSTEAD("saved-instead", PhotoText.SAVED_INSTEAD),
}

sealed interface PhotoPhase {
    data object Closed : PhotoPhase

    data object WaitingForPicture : PhotoPhase

    data class Open(
        val hasPhoto: Boolean,
        val message: String?,
    ) : PhotoPhase

    data class TellingAboutScreenshot(val untilMs: Double) : PhotoPhase

    data class ControlsHidden(val untilMs: Double) : PhotoPhase
}

sealed interface PhotoAction {
    data class Asked(
        val isWalking: Boolean,
        val hasCameraPicture: Boolean,
        val atMs: Double,
    ) : PhotoAction

    data object Made : PhotoAction

    data object Failed : PhotoAction

    data class Sent(val outcome: PhotoSending) : PhotoAction

    data class TimePassed(val atMs: Double) : PhotoAction

    data object ScreenTouched : PhotoAction

    data object Interrupted : PhotoAction

    data object SheetClosed : PhotoAction
}

object PhotoReducer {
    const val TELLING_MS = 5_000.0
    const val HIDDEN_MS = 7_000.0

    fun reduce(
        phase: PhotoPhase,
        action: PhotoAction,
    ): PhotoPhase =
        when (action) {
            is PhotoAction.Asked -> if (phase is PhotoPhase.Closed) asked(action) else phase
            is PhotoAction.Made -> phase.whenWaiting(PhotoPhase.Open(hasPhoto = true, message = null))
            is PhotoAction.Failed -> phase.whenWaiting(PhotoPhase.Open(hasPhoto = false, PhotoText.NOT_MADE))
            is PhotoAction.Sent ->
                if (phase is PhotoPhase.Open) phase.copy(message = action.outcome.message) else phase
            is PhotoAction.TimePassed -> later(phase, action.atMs)
            is PhotoAction.ScreenTouched -> if (phase is PhotoPhase.ControlsHidden) PhotoPhase.Closed else phase
            is PhotoAction.Interrupted -> if (phase is PhotoPhase.Open) phase else PhotoPhase.Closed
            is PhotoAction.SheetClosed -> if (phase is PhotoPhase.Open) PhotoPhase.Closed else phase
        }

    private fun asked(action: PhotoAction.Asked): PhotoPhase =
        when {
            action.isWalking -> PhotoPhase.TellingAboutScreenshot(untilMs = action.atMs + TELLING_MS)
            action.hasCameraPicture -> PhotoPhase.WaitingForPicture
            else -> PhotoPhase.Open(hasPhoto = false, PhotoText.CAMERA_IS_OFF)
        }

    private fun later(
        phase: PhotoPhase,
        atMs: Double,
    ): PhotoPhase =
        when (phase) {
            is PhotoPhase.TellingAboutScreenshot ->
                if (atMs >= phase.untilMs) PhotoPhase.ControlsHidden(untilMs = atMs + HIDDEN_MS) else phase
            is PhotoPhase.ControlsHidden -> if (atMs >= phase.untilMs) PhotoPhase.Closed else phase
            is PhotoPhase.Closed,
            is PhotoPhase.WaitingForPicture,
            is PhotoPhase.Open,
            -> phase
        }

    private fun PhotoPhase.whenWaiting(next: PhotoPhase): PhotoPhase =
        if (this is PhotoPhase.WaitingForPicture) next else this
}
