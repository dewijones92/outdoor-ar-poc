@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.sphere.BuiltInSpherePicture
import com.dewijones.outdoorar.ar.sphere.SphereGeometry
import com.dewijones.outdoorar.ar.sphere.SpherePictureAction
import com.dewijones.outdoorar.ar.sphere.SpherePictureLabel
import com.dewijones.outdoorar.ar.sphere.SpherePicturePhase
import com.dewijones.outdoorar.ar.sphere.SpherePictureProblem
import com.dewijones.outdoorar.ar.sphere.SpherePictureReducer
import com.dewijones.outdoorar.ar.sphere.SpherePictureRules
import com.dewijones.outdoorar.ar.sphere.SpherePictureState
import com.dewijones.outdoorar.ar.sphere.SpherePictureText
import com.dewijones.outdoorar.ar.sphere.SphereShaders
import com.dewijones.outdoorar.ar.sphere.SphereTurn
import com.dewijones.outdoorar.ar.state.ControlDeckMode

@JsExport
class WebSphereMesh {
    private val geometry = SphereGeometry()
    val vertices: FloatArray = geometry.vertices
    val indices: ShortArray = geometry.indices
    val strideBytes: Int = SphereGeometry.STRIDE_BYTES
    val texCoordOffsetBytes: Int = SphereGeometry.TEX_COORD_OFFSET_BYTES
}

@JsExport
class WebSphereShaders {
    val vertex: String = SphereShaders.VERTEX
    val fragment: String = SphereShaders.PREMULTIPLIED_FRAGMENT
    val positionAttribute: String = SphereShaders.POSITION_ATTRIBUTE
    val texCoordAttribute: String = SphereShaders.TEX_COORD_ATTRIBUTE
    val mvpUniform: String = SphereShaders.MVP_UNIFORM
    val opacityUniform: String = SphereShaders.OPACITY_UNIFORM
    val textureUniform: String = SphereShaders.TEXTURE_UNIFORM
}

@JsExport
class WebSphereDraw(
    val mvpMatrix: FloatArray,
    val opacity: Float,
)

@JsExport
class WebSphereSize(
    val width: Int,
    val height: Int,
)

@JsExport
class WebBuiltInSphere(
    val id: String,
    val name: String,
    val fileName: String,
    val isOfferedFirst: Boolean,
)

@JsExport
class WebSphereLabel(
    val id: String,
    val text: String,
)

@JsExport
class WebSphereView(
    val message: String?,
    val isOpening: Boolean,
    val isOff: Boolean,
    val hint: String,
    val opacityPercent: Int,
    val opacityText: String,
    val controlsOpen: Boolean,
    val offersKept: Boolean,
    val isChosen: Boolean,
)

@JsExport
fun builtInSpheres(): Array<WebBuiltInSphere> =
    BuiltInSpherePicture.entries
        .map {
            WebBuiltInSphere(
                id = it.id,
                name = it.displayName,
                fileName = it.fileName,
                isOfferedFirst = it == BuiltInSpherePicture.OFFERED_FIRST,
            )
        }
        .toTypedArray()

@JsExport
fun sphereLabels(): Array<WebSphereLabel> =
    SpherePictureLabel.entries
        .map { WebSphereLabel(id = it.id, text = it.text) }
        .toTypedArray()

@JsExport
fun sphereTextureSize(
    width: Int,
    height: Int,
    deviceMaxSide: Int,
): WebSphereSize? = PixelSize.ofOrNull(width, height)?.let { SpherePictureRules.fitted(it, deviceMaxSide).toWeb() }

private fun PixelSize.toWeb(): WebSphereSize = WebSphereSize(width = width, height = height)

private const val NO_REQUEST = 0
private const val PROBLEM_CANNOT_SHOW = "cannot-show"
private const val PROBLEM_KEPT_GONE = "kept-gone"
private const val PROBLEM_NOT_FETCHED = "not-fetched"

@JsExport
@Suppress("TooManyFunctions")
class WebSphere(private val engine: WebEngine) {
    private var state = SpherePictureState()

    fun openBuiltIn(id: String): Int {
        val picture = BuiltInSpherePicture.entries.firstOrNull { it.id == id } ?: return NO_REQUEST
        return requestFor(SpherePictureAction.OpenBuiltIn(picture))
    }

    fun openFile(bytes: Double): Int = requestFor(SpherePictureAction.OpenFile(bytes))

    fun openKept(): Int = requestFor(SpherePictureAction.OpenKept)

    fun isOpening(request: Int): Boolean = (state.phase as? SpherePicturePhase.Opening)?.request == request

    fun measured(
        request: Int,
        width: Int,
        height: Int,
        deviceMaxSide: Int,
    ): WebSphereSize? {
        dispatch(SpherePictureAction.Measured(request, PixelSize.ofOrNull(width, height), deviceMaxSide))
        return (state.phase as? SpherePicturePhase.Opening)
            ?.takeIf { it.request == request }
            ?.measured
            ?.size
            ?.toWeb()
    }

    fun opened(request: Int) = dispatch(SpherePictureAction.Opened(request, engine.groundFacing()))

    fun failed(
        request: Int,
        problem: String,
    ) {
        val reason =
            when (problem) {
                PROBLEM_CANNOT_SHOW -> SpherePictureProblem.CannotShow
                PROBLEM_KEPT_GONE -> SpherePictureProblem.KeptGone
                PROBLEM_NOT_FETCHED -> SpherePictureProblem.NotFetched
                else -> SpherePictureProblem.Unreadable
            }
        dispatch(SpherePictureAction.Failed(request, reason))
    }

    fun vanished() = dispatch(SpherePictureAction.Vanished)

    fun problemSeen() = dispatch(SpherePictureAction.ProblemSeen)

    fun setOpacityPercent(percent: Int) = dispatch(SpherePictureAction.SetOpacity(opacityOf(percent)))

    fun turn(direction: String) {
        val turn = SphereTurn.entries.firstOrNull { it.name == direction } ?: return
        dispatch(SpherePictureAction.Turn(turn))
    }

    fun putMiddleHere() = dispatch(SpherePictureAction.PutMiddle(engine.groundFacing()))

    fun openControls(): Boolean {
        dispatch(SpherePictureAction.SetControls(ControlDeckMode.EXPANDED))
        return state.phase.resting != null
    }

    fun closeControls() = dispatch(SpherePictureAction.SetControls(ControlDeckMode.COMPACT))

    fun directionLost() = dispatch(SpherePictureAction.DirectionLost)

    fun remove(): Boolean {
        val wasChosen = state.showsChosen
        dispatch(SpherePictureAction.Remove)
        return wasChosen
    }

    fun keptFound(opacityPercent: Int) = dispatch(SpherePictureAction.KeptFound(opacityOf(opacityPercent)))

    fun keepFinished(
        request: Int,
        worked: Boolean,
    ) = dispatch(SpherePictureAction.KeepFinished(request, worked))

    fun forgetKept() = dispatch(SpherePictureAction.ForgetKept)

    fun forgetFinished(worked: Boolean) = dispatch(SpherePictureAction.ForgetFinished(worked))

    fun view(): WebSphereView {
        val showing = state.phase.resting
        val percent = (showing?.opacity ?: Opacity.DEFAULT).percentInt()
        return WebSphereView(
            message = SpherePictureText.message(state),
            isOpening = state.phase is SpherePicturePhase.Opening,
            isOff = state.phase is SpherePicturePhase.Off,
            hint = SpherePictureText.hint(state),
            opacityPercent = percent,
            opacityText = "$percent%",
            controlsOpen = showing?.controls == ControlDeckMode.EXPANDED,
            offersKept = state.offersKept,
            isChosen = state.showsChosen,
        )
    }

    fun draw(): WebSphereDraw? {
        val showing = state.phase.resting?.takeIf { it.opacity.isVisible } ?: return null
        return WebSphereDraw(mvpMatrix = engine.skyMvp(showing.modelMatrix()), opacity = showing.opacity.value)
    }

    fun recordingText(): String = SpherePictureText.forRecording(state)

    private fun requestFor(action: SpherePictureAction): Int {
        dispatch(action)
        return (state.phase as? SpherePicturePhase.Opening)?.request ?: NO_REQUEST
    }

    private fun opacityOf(percent: Int): Opacity = Opacity.clamped(percent / 100f)

    private fun dispatch(action: SpherePictureAction) {
        state = SpherePictureReducer.reduce(state, action)
    }
}
