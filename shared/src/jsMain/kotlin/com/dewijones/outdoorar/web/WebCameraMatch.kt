@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.match.CameraMatchMemory
import com.dewijones.outdoorar.ar.match.CameraMatchText
import com.dewijones.outdoorar.ar.match.GreyPicture

@JsExport
class WebCameraMatch(private val engine: WebEngine) {
    val pictureLongSide: Int = GreyPicture.LONG_SIDE

    fun wantsPicture(nowMs: Double): Boolean = engine.pictureMoment() != null && engine.cameraMatch.wantsPicture(nowMs)

    fun picture(
        width: Int,
        height: Int,
        levels: ByteArray,
        costMs: Double,
        nowMs: Double,
    ) {
        val moment = engine.pictureMoment() ?: return
        val picture = GreyPicture.ofBytes(width, height, levels) ?: return
        engine.cameraMatch.picture(picture, moment, costMs, nowMs)
    }

    fun drainNews(): Array<String> = engine.cameraMatch.drainNews().toTypedArray()

    fun memory(): String? = CameraMatchMemory.of(engine.cameraMatch.state)?.toText()

    fun remember(text: String): Boolean {
        val memory = CameraMatchMemory.parse(text) ?: return false
        engine.cameraMatch.remember(memory)
        return true
    }

    fun explanation(): String = CameraMatchText.explain(engine.cameraMatch.state)
}
