package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import java.util.Locale

object ScenePlacementLog {
    const val TAG = "OutdoorArGeo"
    private const val PREFIX = "dewidebug geo:"

    fun linesFor(
        before: ArEngineState,
        action: ArEngineAction,
        after: ArEngineState,
    ): List<String> =
        listOfNotNull(
            worldLine(before, after),
            endedLine(before.sceneEditor.survey, action, after.sceneEditor.survey),
            startedLine(before.sceneEditor.survey, after.sceneEditor.survey),
            placementLine(before.sceneEditor, after.sceneEditor),
        ).map { "$PREFIX $it" }

    private fun worldLine(
        before: ArEngineState,
        after: ArEngineState,
    ): String? =
        if (before.trackingWorld == after.trackingWorld) {
            null
        } else {
            "tracking world ${before.trackingWorld} -> ${after.trackingWorld}"
        }

    private fun endedLine(
        before: SurveyRequest?,
        action: ArEngineAction,
        after: SurveyRequest?,
    ): String? =
        when {
            action is ArEngineAction.SurveyFinished && before?.id != action.surveyId ->
                "measurement ${action.surveyId} discarded as stale, wanted=${before?.id}"
            action is ArEngineAction.SurveyFinished ->
                "measurement ${action.surveyId} ended ${describe(action)}"
            before != null && before.id != after?.id ->
                "measurement ${before.id} cancelled"
            else -> null
        }

    private fun startedLine(
        before: SurveyRequest?,
        after: SurveyRequest?,
    ): String? {
        if (after == null || after == before) return null
        val verb = if (after.world.canBeSurveyed) "started" else "waiting for tracking"
        return "measurement ${after.id} $verb purpose=${after.purpose} world=${after.world}"
    }

    private fun describe(action: ArEngineAction.SurveyFinished): String =
        when (val outcome = action.outcome) {
            is SurveyOutcome.Failed -> "result=failed problem=${outcome.problem}"
            is SurveyOutcome.Measured -> {
                val survey = outcome.survey
                String.format(
                    Locale.US,
                    "result=ok gps_accuracy_m=%.1f gps_confirmed=%b world_true_north_deg=%.1f " +
                        "north_spread_deg=%.2f north_reading=%s compass=%s yaw_nudge_deg=%.1f",
                    survey.phone.accuracyMeters?.value ?: Float.NaN,
                    survey.isPositionConfirmed,
                    survey.trueNorth.value,
                    survey.northSpread.value,
                    if (survey.isNorthSettled) "settled" else "cut_off",
                    survey.compassTrust,
                    action.yawNudge.value,
                )
            }
        }

    private fun placementLine(
        before: SceneEditorState,
        after: SceneEditorState,
    ): String? {
        val sameScene = before.activeScene?.id == after.activeScene?.id
        if (after.activeScene == null || (sameScene && before.placement == after.placement)) return null
        return when (val placement = after.placement) {
            is ScenePlacement.NotAnchored -> "scene not anchored problem=${placement.problem} ${offsets(placement)}"
            is ScenePlacement.Locating -> "scene hidden until placed"
            is ScenePlacement.Placed ->
                String.format(
                    Locale.US,
                    "scene placed by=%s %s distance_m=%.1f direction=%s",
                    placement.evidence.purpose,
                    offsets(placement),
                    placement.evidence.bearing.distance.value,
                    placement.evidence.bearing.direction.displayName,
                )
            is ScenePlacement.Adjusted -> "scene adjusted manually ${offsets(placement)}"
            is ScenePlacement.ShownHere ->
                "scene shown here reason=${describe(placement.reason)} ${offsets(placement)}"
        }
    }

    private fun describe(reason: ShownHereReason): String =
        when (reason) {
            is ShownHereReason.SurveyFailed -> reason.problem.toString()
            is ShownHereReason.TooFar ->
                String.format(
                    Locale.US,
                    "TooFar distance_m=%.0f direction=%s",
                    reason.bearing.distance.value,
                    reason.bearing.direction.displayName,
                )
        }

    private fun offsets(placement: ScenePlacement): String =
        String.format(
            Locale.US,
            "heading_deg=%.1f shift_x_m=%.2f shift_z_m=%.2f sky_turn_deg=%.1f",
            placement.transform.heading.value,
            placement.transform.shiftX.value,
            placement.transform.shiftZ.value,
            placement.transform.skyTurn.value,
        )
}
