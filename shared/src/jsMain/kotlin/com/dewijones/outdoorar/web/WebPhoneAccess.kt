@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.access.CameraPicture
import com.dewijones.outdoorar.ar.access.CameraProblem
import com.dewijones.outdoorar.ar.access.PhoneAccess
import com.dewijones.outdoorar.ar.access.PhoneAccessAction
import com.dewijones.outdoorar.ar.access.PhoneAccessReducer
import com.dewijones.outdoorar.ar.access.PhoneAccessText

@JsExport
class WebAccessCard internal constructor(
    val title: String,
    val words: String,
)

@JsExport
class WebPhoneAccess {
    val opening: String = PhoneAccessText.OPENING
    val tryAgain: String = PhoneAccessText.TRY_AGAIN
    val carryOn: String = PhoneAccessText.CARRY_ON
    val notOffered: String = CameraProblem.NOT_OFFERED_BY_THE_BROWSER

    private var state = PhoneAccess()

    fun cameraOpening() = dispatch(PhoneAccessAction.CameraOpening)

    fun cameraShown(atMs: Double) = dispatch(PhoneAccessAction.CameraShown(atMs))

    fun cameraFailed(errorName: String) =
        dispatch(PhoneAccessAction.CameraFailed(CameraProblem.ofErrorName(errorName)))

    fun cameraTaken(atMs: Double): Boolean {
        dispatch(PhoneAccessAction.CameraTaken(atMs))
        return isOpening()
    }

    fun cameraPutAway() = dispatch(PhoneAccessAction.CameraPutAway)

    fun motionAnswered(isRefused: Boolean) = dispatch(PhoneAccessAction.MotionAnswered(isRefused))

    fun carryOnWithout() = dispatch(PhoneAccessAction.CarryOnWithout)

    fun isOpening(): Boolean = state.camera == CameraPicture.Opening

    fun card(): WebAccessCard? = PhoneAccessText.card(state)?.let { WebAccessCard(it.title, it.words) }

    private fun dispatch(action: PhoneAccessAction) {
        state = PhoneAccessReducer.reduce(state, action)
    }
}
