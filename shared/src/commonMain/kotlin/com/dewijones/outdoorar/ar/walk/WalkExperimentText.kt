package com.dewijones.outdoorar.ar.walk

import kotlin.math.ceil

object WalkExperimentText {
    const val TITLE = "Walk around (experiment)"
    const val SWITCH = "Walk around on this phone"
    const val POWERED_BY = "Powered by 8th Wall."
    const val NOTICE =
        "This product includes the XR Engine software developed by Niantic Spatial, Inc. " +
            "Copyright © 2026 Niantic Spatial, Inc. All rights reserved."
    const val TERMS =
        "It is used under the XR Engine License Agreement, which says that it comes as it is, without any warranty. " +
            "Niantic Spatial did not make this app and has not approved it."
    const val LICENSE_LINK = "Read the XR Engine licence"
    const val LICENSE_ADDRESS = "https://github.com/8thwall/engine/blob/main/LICENSE"

    private const val OPEN_WHEN_OFF = "Try walking around"
    private const val OPEN_WHEN_ON = "Experiment: on"
    private const val BYTES_PER_MEGABYTE = 1_000_000.0

    fun openLabel(choice: WalkExperiment): String =
        when (choice) {
            WalkExperiment.OFF -> OPEN_WHEN_OFF
            WalkExperiment.ON -> OPEN_WHEN_ON
        }

    fun explanation(downloadBytes: Double): List<String> =
        listOf(
            "Walk up to objects and around them, instead of only turning to look at them.",
            "iPhones and iPads can't do this by themselves, so the app uses an extra part made by another company.",
            "It is an experiment. Objects may wobble, slide or have the wrong size.",
            "The first time you tap ${WalkText.START}, that part is downloaded: about " +
                "${megabytes(downloadBytes)} MB. Use Wi-Fi if you can. The app then keeps it, so it also works " +
                "without internet.",
            "The camera's picture stays on this phone.",
            "You can turn it off again at any time. That also deletes the download.",
        )

    private fun megabytes(bytes: Double): Int = ceil(bytes / BYTES_PER_MEGABYTE).toInt()
}
