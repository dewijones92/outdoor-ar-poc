package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.state.ArEngineState

enum class BuiltInSpherePicture(
    val id: String,
    val displayName: String,
    val fileName: String,
    val front: Degrees = Degrees.ZERO,
) {
    ROMAN_FORT(
        id = "roman-fort",
        displayName = "Roman fort",
        fileName = "roman_fort_sphere.png",
        front = Degrees(-27f),
    ),
    GARDEN_SAMPLE(
        id = "garden-sample",
        displayName = ArEngineState.DEFAULT_TEXTURE_LABEL,
        fileName = "sample_garden_sphere.png",
    ),
    ;

    companion object {
        val OFFERED_FIRST = ROMAN_FORT
    }
}
