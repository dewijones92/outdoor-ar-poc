package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.scene.CompassDirection
import com.dewijones.outdoorar.ar.scene.SceneTransform

data class SceneBearing(
    val distance: Meters,
    val direction: CompassDirection,
)

data class PlacementEvidence(
    val purpose: SurveyPurpose,
    val bearing: SceneBearing,
    val accuracy: PositiveMeters?,
    val compassTrust: CompassTrust,
)

sealed interface ShownHereReason {
    data class SurveyFailed(val problem: SurveyProblem) : ShownHereReason

    data class TooFar(val bearing: SceneBearing) : ShownHereReason
}

sealed interface ScenePlacement {
    val transform: SceneTransform

    data class NotAnchored(
        override val transform: SceneTransform = SceneTransform(),
        val problem: SurveyProblem? = null,
    ) : ScenePlacement

    data object Locating : ScenePlacement {
        override val transform = SceneTransform()
    }

    data class Placed(
        override val transform: SceneTransform,
        val evidence: PlacementEvidence,
    ) : ScenePlacement

    data class Adjusted(
        override val transform: SceneTransform,
    ) : ScenePlacement

    data class ShownHere(
        override val transform: SceneTransform = SceneTransform(),
        val reason: ShownHereReason,
    ) : ScenePlacement

    fun adjusted(updated: SceneTransform = transform): ScenePlacement =
        when (this) {
            is NotAnchored -> copy(transform = updated)
            is Locating -> this
            is Placed -> Adjusted(transform = updated)
            is Adjusted -> copy(transform = updated)
            is ShownHere -> copy(transform = updated)
        }
}
