@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.photo.PhotoAction
import com.dewijones.outdoorar.ar.photo.PhotoFrame
import com.dewijones.outdoorar.ar.photo.PhotoLabel
import com.dewijones.outdoorar.ar.photo.PhotoPhase
import com.dewijones.outdoorar.ar.photo.PhotoReducer
import com.dewijones.outdoorar.ar.photo.PhotoSending
import com.dewijones.outdoorar.ar.photo.PhotoText

@JsExport
class WebPhotoLabel(
    val id: String,
    val text: String,
)

@JsExport
fun photoLabels(): Array<WebPhotoLabel> =
    PhotoLabel.entries
        .map { WebPhotoLabel(id = it.id, text = it.text) }
        .toTypedArray()

@JsExport
class WebPhotoFrame(
    val left: Int,
    val top: Int,
    val partWidth: Int,
    val partHeight: Int,
    val width: Int,
    val height: Int,
)

@JsExport
class WebPhotoView(
    val isWaiting: Boolean,
    val isSheetOpen: Boolean,
    val hasPhoto: Boolean,
    val message: String?,
    val screenshotAdvice: String?,
    val hidesControls: Boolean,
    val changesAtMs: Double?,
)

@JsExport
class WebPhoto(private val engine: WebEngine) {
    private var phase: PhotoPhase = PhotoPhase.Closed

    fun ask(
        isWalking: Boolean,
        hasCameraPicture: Boolean,
        nowMs: Double,
    ) = dispatch(PhotoAction.Asked(isWalking, hasCameraPicture, nowMs))

    fun frameFor(
        pictureWidth: Int,
        pictureHeight: Int,
    ): WebPhotoFrame? {
        val picture = PixelSize.ofOrNull(pictureWidth, pictureHeight) ?: return null
        val frame = PhotoFrame.of(picture, engine.viewport)
        return WebPhotoFrame(
            left = frame.left,
            top = frame.top,
            partWidth = frame.part.width,
            partHeight = frame.part.height,
            width = frame.size.width,
            height = frame.size.height,
        )
    }

    fun draws(nowMs: Double): Array<WebDraw> {
        engine.showsSelection = false
        return engine.draws(nowMs).also { settleSelection() }
    }

    fun made() = dispatch(PhotoAction.Made)

    fun failed() = dispatch(PhotoAction.Failed)

    fun sent(outcome: String) {
        PhotoSending.entries.firstOrNull { it.id == outcome }?.let { dispatch(PhotoAction.Sent(it)) }
    }

    fun timePassed(nowMs: Double) = dispatch(PhotoAction.TimePassed(nowMs))

    fun screenTouched() = dispatch(PhotoAction.ScreenTouched)

    fun interrupted() = dispatch(PhotoAction.Interrupted)

    fun sheetClosed() = dispatch(PhotoAction.SheetClosed)

    fun fileName(nowMs: Double): String = PhotoText.fileName(utcStamp(nowMs))

    fun view(): WebPhotoView {
        val current = phase
        val open = current as? PhotoPhase.Open
        val telling = current as? PhotoPhase.TellingAboutScreenshot
        val hidden = current as? PhotoPhase.ControlsHidden
        return WebPhotoView(
            isWaiting = current is PhotoPhase.WaitingForPicture,
            isSheetOpen = open != null,
            hasPhoto = open?.hasPhoto == true,
            message = open?.message,
            screenshotAdvice = telling?.let { PhotoText.TAKE_A_SCREENSHOT },
            hidesControls = hidden != null,
            changesAtMs = telling?.untilMs ?: hidden?.untilMs,
        )
    }

    private fun dispatch(action: PhotoAction) {
        phase = PhotoReducer.reduce(phase, action)
        settleSelection()
    }

    private fun settleSelection() {
        engine.showsSelection = phase !is PhotoPhase.ControlsHidden
    }
}
