package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.CompassTrust
import com.dewijones.outdoorar.ar.geo.PlacementEvidence
import com.dewijones.outdoorar.ar.geo.SceneBearing
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.SurveyPurpose
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectPlacer
import com.dewijones.outdoorar.ar.text.FixedDecimal

object ScenePlacementText {
    private val HERE_DISTANCE = Meters(1f)

    fun statusFor(editor: SceneEditorState): String? {
        val scene = editor.activeScene ?: return null
        return when (editor.survey?.purpose) {
            SurveyPurpose.FIND_SCENE -> "Finding your position..."
            SurveyPurpose.SAVE_NEW_SCENE -> "Saving this spot... You can add objects while you wait."
            SurveyPurpose.SAVE_SPOT -> "Saving this spot..."
            null -> placementStatus(scene.name, editor.placement)
        }
    }

    fun whereToTap(
        asset: AssetId,
        placement: ScenePlacement,
    ): String =
        when (placement) {
            is ScenePlacement.Locating -> "Wait until your position is found, then place the ${asset.displayName}."
            is ScenePlacement.NotAnchored,
            is ScenePlacement.Placed,
            is ScenePlacement.Adjusted,
            is ScenePlacement.ShownHere,
            ->
                if (SceneObjectPlacer.hasGate(asset)) {
                    "Tap where you want the gate of the ${asset.displayName}. It needs about 30 m of space."
                } else {
                    "Tap where you want the ${asset.displayName}"
                }
        }

    fun spotNotSaved(problem: SurveyProblem): String = "Spot not saved: ${describe(problem)}"

    fun sceneSummary(
        scene: ArScene,
        here: GeoOrigin?,
    ): String = "${scene.objects.size} obj | ${spotLabel(scene, here)}"

    fun spotLabel(
        scene: ArScene,
        here: GeoOrigin?,
    ): String {
        val anchor = scene.anchor
        return when {
            anchor == null -> "no spot"
            here == null -> "spot saved"
            else -> distance(here.distanceTo(anchor.origin))
        }
    }

    fun distance(meters: Meters): String =
        if (meters.value >= 1000f) {
            "${FixedDecimal.format(meters.value / 1000f, 1)} km"
        } else {
            "${FixedDecimal.format(meters.value, 0)} m"
        }

    private fun placementStatus(
        sceneName: String,
        placement: ScenePlacement,
    ): String =
        when (placement) {
            is ScenePlacement.NotAnchored ->
                placement.problem?.let { spotNotSaved(it) } ?: "No saved spot. Tap Align, then Save this spot."
            is ScenePlacement.Locating -> "Finding your position..."
            is ScenePlacement.Placed -> placedStatus(sceneName, placement.evidence)
            is ScenePlacement.Adjusted ->
                "$sceneName adjusted from its saved spot. Tap Save this spot to keep it here."
            is ScenePlacement.ShownHere -> shownHereStatus(sceneName, placement.reason)
        }

    private fun placedStatus(
        sceneName: String,
        evidence: PlacementEvidence,
    ): String {
        val outcome =
            when (evidence.purpose) {
                SurveyPurpose.FIND_SCENE -> "$sceneName is at its saved spot, ${whereFromHere(evidence.bearing)}."
                SurveyPurpose.SAVE_NEW_SCENE,
                SurveyPurpose.SAVE_SPOT,
                -> "Spot saved."
            }
        val accuracy = evidence.accuracy?.let { " GPS is within ${distance(it.toMeters())}." }.orEmpty()
        val compass =
            when (evidence.compassTrust) {
                CompassTrust.GOOD -> ""
                CompassTrust.LOW,
                CompassTrust.UNRELIABLE,
                -> " Compass accuracy is low, so it may be turned. Move the phone in a figure of eight and try again."
            }
        return outcome + accuracy + compass
    }

    private fun shownHereStatus(
        sceneName: String,
        reason: ShownHereReason,
    ): String =
        when (reason) {
            is ShownHereReason.SurveyFailed ->
                "$sceneName is shown around you, not at its saved spot: ${describe(reason.problem)}"
            is ShownHereReason.TooFar ->
                "$sceneName is ${whereFromHere(reason.bearing)}, so it is shown here instead."
        }

    private fun whereFromHere(bearing: SceneBearing): String =
        if (bearing.distance < HERE_DISTANCE) {
            "right where you are"
        } else {
            "${distance(bearing.distance)} ${bearing.direction.displayName}"
        }

    private fun describe(problem: SurveyProblem): String =
        when (problem) {
            is SurveyProblem.PermissionMissing -> "precise location is not allowed for this app."
            is SurveyProblem.LocationOff -> "location is turned off on this phone."
            is SurveyProblem.NoCompass -> "this phone has no compass."
            is SurveyProblem.NotTracking -> "tracking had not started. Move the phone slowly, then try again."
            is SurveyProblem.NoFix -> "no GPS position arrived. Try again with a clear view of the sky."
            is SurveyProblem.PoorFix ->
                "GPS is only within ${distance(problem.accuracy.toMeters())}. Try again with a clear view of the sky."
            is SurveyProblem.CompassSilent -> "the compass gave no reading. Try again."
            is SurveyProblem.CompassUnreliable ->
                "the compass needs calibrating. Move the phone in a figure of eight, then try again."
            is SurveyProblem.CompassUnsteady ->
                "the compass was unsteady. Move away from metal, move the phone in a figure of eight, then try again."
            is SurveyProblem.PhoneTurning -> "the phone was turning too fast. Hold it steady, then try again."
            is SurveyProblem.ViewReset -> "the view was reset first. Tap Align, then Save this spot."
            is SurveyProblem.Replaying -> "a recording is being replayed."
        }
}
