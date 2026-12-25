package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.state.ArEngineState

enum class BuiltInSpherePicture(
    val id: String,
    val displayName: String,
    val fileName: String,
) {
    GARDEN_SAMPLE(
        id = "garden-sample",
        displayName = ArEngineState.DEFAULT_TEXTURE_LABEL,
        fileName = "sample_garden_sphere.png",
    ),
}
