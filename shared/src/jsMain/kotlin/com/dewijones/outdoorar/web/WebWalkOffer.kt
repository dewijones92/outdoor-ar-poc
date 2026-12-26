@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.capability.DeviceCapability
import com.dewijones.outdoorar.ar.walk.WalkBrowser
import com.dewijones.outdoorar.ar.walk.WalkExperiment
import com.dewijones.outdoorar.ar.walk.WalkExperimentText
import com.dewijones.outdoorar.ar.walk.WalkOffer
import com.dewijones.outdoorar.ar.walk.WalkSource

@JsExport
class WebWalkOffer(
    hasWebXrAr: Boolean,
    isApplePhone: Boolean,
    hasCamera: Boolean,
    hasMotionSensors: Boolean,
    hasWebGl2: Boolean,
    hasWasmSimd: Boolean,
    remembered: String?,
) {
    private val browser =
        WalkBrowser(
            hasWebXrAr = hasWebXrAr,
            isApplePhone = isApplePhone,
            hasCamera = hasCamera,
            hasMotionSensors = hasMotionSensors,
            hasWebGl2 = hasWebGl2,
            hasWasmSimd = hasWasmSimd,
        )
    private var choice = WalkExperiment.ofRemembered(remembered)

    internal val offer: WalkOffer
        get() = WalkOffer.of(browser, choice)

    val mayWalk: Boolean
        get() = offer.source != null

    val isExperiment: Boolean
        get() = offer is WalkOffer.Experiment

    val usesEighthWall: Boolean
        get() = offer.source is WalkSource.EighthWall

    val sourceId: String
        get() = offer.source?.id ?: "none"

    val openLabel: String
        get() = WalkExperimentText.openLabel(choice)

    val startModeText: String
        get() = DeviceCapability.lookAroundModeText(offer)

    fun turn(isOn: Boolean): String? {
        choice = WalkExperiment.of(isOn)
        return choice.remembered
    }
}

@JsExport
class WebWalkExperimentTexts {
    val title: String = WalkExperimentText.TITLE
    val switchLabel: String = WalkExperimentText.SWITCH
    val notice: String = WalkExperimentText.NOTICE
    val terms: String = WalkExperimentText.TERMS
    val licenseLink: String = WalkExperimentText.LICENSE_LINK
    val licenseAddress: String = WalkExperimentText.LICENSE_ADDRESS

    fun explanation(downloadBytes: Double): Array<String> = WalkExperimentText.explanation(downloadBytes).toTypedArray()
}
