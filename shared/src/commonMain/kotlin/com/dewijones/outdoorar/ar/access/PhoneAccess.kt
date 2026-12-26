package com.dewijones.outdoorar.ar.access

enum class CameraProblem {
    NOT_ALLOWED,
    NOT_FOUND,
    NOT_OFFERED,
    BUSY,
    STOPPED,
    ;

    companion object {
        const val NOT_OFFERED_BY_THE_BROWSER = "NotOffered"

        fun ofErrorName(name: String): CameraProblem =
            when (name) {
                "NotAllowedError", "SecurityError" -> NOT_ALLOWED
                "NotFoundError", "OverconstrainedError" -> NOT_FOUND
                NOT_OFFERED_BY_THE_BROWSER -> NOT_OFFERED
                else -> BUSY
            }
    }
}

sealed interface CameraPicture {
    data object Off : CameraPicture

    data object Opening : CameraPicture

    data class Showing(val sinceMs: Double) : CameraPicture

    data class Missing(val problem: CameraProblem) : CameraPicture
}

data class PhoneAccess(
    val camera: CameraPicture = CameraPicture.Off,
    val isMotionRefused: Boolean = false,
)

sealed interface PhoneAccessAction {
    data object CameraOpening : PhoneAccessAction

    data class CameraShown(val atMs: Double) : PhoneAccessAction

    data class CameraFailed(val problem: CameraProblem) : PhoneAccessAction

    data class CameraTaken(val atMs: Double) : PhoneAccessAction

    data object CameraPutAway : PhoneAccessAction

    data class MotionAnswered(val isRefused: Boolean) : PhoneAccessAction

    data object CarryOnWithout : PhoneAccessAction
}

object PhoneAccessReducer {
    const val STEADY_AFTER_MS = 5_000.0

    fun reduce(
        state: PhoneAccess,
        action: PhoneAccessAction,
    ): PhoneAccess =
        when (action) {
            PhoneAccessAction.CameraOpening -> state.copy(camera = CameraPicture.Opening)
            is PhoneAccessAction.CameraShown -> state.copy(camera = CameraPicture.Showing(action.atMs))
            is PhoneAccessAction.CameraFailed -> state.copy(camera = CameraPicture.Missing(action.problem))
            is PhoneAccessAction.CameraTaken -> state.copy(camera = afterTaken(state.camera, action.atMs))
            PhoneAccessAction.CameraPutAway -> state.copy(camera = CameraPicture.Off)
            is PhoneAccessAction.MotionAnswered -> state.copy(isMotionRefused = action.isRefused)
            PhoneAccessAction.CarryOnWithout -> carryOnWithout(state)
        }

    private fun afterTaken(
        camera: CameraPicture,
        atMs: Double,
    ): CameraPicture {
        val wasSteady = camera is CameraPicture.Showing && atMs - camera.sinceMs >= STEADY_AFTER_MS
        return if (wasSteady) CameraPicture.Opening else CameraPicture.Missing(CameraProblem.STOPPED)
    }

    private fun carryOnWithout(state: PhoneAccess): PhoneAccess =
        PhoneAccess(
            camera = if (state.camera is CameraPicture.Missing) CameraPicture.Off else state.camera,
            isMotionRefused = false,
        )
}
