package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import com.dewijones.outdoorar.ar.text.FixedDecimal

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
                val northReading = if (survey.isNorthSettled) "settled" else "cut_off"
                "result=ok gps_accuracy_m=${fixed(survey.phone.accuracyMeters?.value ?: Float.NaN, 1)} " +
                    "gps_confirmed=${survey.isPositionConfirmed} " +
                    "world_true_north_deg=${fixed(survey.trueNorth.value, 1)} " +
                    "north_spread_deg=${fixed(survey.northSpread.value, 2)} north_reading=$northReading " +
                    "compass=${survey.compassTrust} yaw_nudge_deg=${fixed(action.yawNudge.value, 1)}"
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
                "scene placed by=${placement.evidence.purpose} ${offsets(placement)} " +
                    "distance_m=${fixed(placement.evidence.bearing.distance.value, 1)} " +
                    "direction=${placement.evidence.bearing.direction.displayName}"
            is ScenePlacement.Adjusted -> "scene adjusted manually ${offsets(placement)}"
            is ScenePlacement.ShownHere ->
                "scene shown here reason=${describe(placement.reason)} ${offsets(placement)}"
        }
    }

    private fun describe(reason: ShownHereReason): String =
        when (reason) {
            is ShownHereReason.SurveyFailed -> reason.problem.toString()
            is ShownHereReason.TooFar ->
                "TooFar distance_m=${fixed(reason.bearing.distance.value, 0)} " +
                    "direction=${reason.bearing.direction.displayName}"
        }

    private fun offsets(placement: ScenePlacement): String =
        "heading_deg=${fixed(placement.transform.heading.value, 1)} " +
            "shift_x_m=${fixed(placement.transform.shiftX.value, 2)} " +
            "shift_z_m=${fixed(placement.transform.shiftZ.value, 2)} " +
            "sky_turn_deg=${fixed(placement.transform.skyTurn.value, 1)}"

    private fun fixed(
        value: Float,
        decimals: Int,
    ): String = FixedDecimal.format(value, decimals)
}
