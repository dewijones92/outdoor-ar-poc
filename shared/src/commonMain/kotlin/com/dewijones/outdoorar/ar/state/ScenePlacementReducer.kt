package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.DrawnNorth
import com.dewijones.outdoorar.ar.geo.PlacementEvidence
import com.dewijones.outdoorar.ar.geo.SceneAnchoring
import com.dewijones.outdoorar.ar.geo.SceneBearing
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.SurveyPurpose
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.geo.WorldSurvey
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.SceneTransform

internal object ScenePlacementReducer {
    private const val MOVE_STEP_METERS = 0.5f

    fun reduce(
        state: ArEngineState,
        action: ArEngineAction.Placement,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.LocateScene ->
                if (state.sceneEditor.activeScene?.anchor != null && state.trackingWorld.canBeSurveyed) {
                    locate(state)
                } else {
                    state
                }
            is ArEngineAction.SaveSceneSpot -> reduceSaveSpot(state)
            is ArEngineAction.MoveScene -> reduceMove(state, action)
            is ArEngineAction.SurveyFinished -> reduceSurveyFinished(state, action)
        }

    fun placeOpenedScene(state: ArEngineState): ArEngineState =
        if (state.sceneEditor.activeScene?.anchor == null) {
            settle(state, ScenePlacement.NotAnchored())
        } else {
            locate(state)
        }

    fun anchorNewScene(state: ArEngineState): ArEngineState =
        when (state.trackingWorld) {
            TrackingWorld.REPLAY ->
                settle(state, ScenePlacement.NotAnchored(problem = SurveyProblem.Replaying))
            TrackingWorld.NONE,
            TrackingWorld.GYRO,
            TrackingWorld.ARCORE,
            -> startSurvey(settle(state, ScenePlacement.NotAnchored()), SurveyPurpose.SAVE_NEW_SCENE)
        }

    fun followWorld(
        previous: ArEngineState,
        next: ArEngineState,
        action: ArEngineAction,
    ): ArEngineState {
        if (previous.trackingWorld == next.trackingWorld) return next
        val editor = next.sceneEditor
        val scene = editor.activeScene ?: return next
        val interrupted = editor.survey?.purpose
        val kept = transformKept(previous, next, action)
        return when {
            scene.anchor != null -> locate(next).withBannerIfSaveWasInterrupted(interrupted)
            interrupted == SurveyPurpose.SAVE_NEW_SCENE && scene.objects.isEmpty() -> anchorNewScene(next)
            interrupted != null -> settle(next, ScenePlacement.NotAnchored(kept, SurveyProblem.ViewReset))
            else -> settle(next, ScenePlacement.NotAnchored(kept, problemOf(editor.placement)))
        }
    }

    private fun transformKept(
        previous: ArEngineState,
        next: ArEngineState,
        action: ArEngineAction,
    ): SceneTransform {
        val transform = previous.sceneEditor.placement.transform
        val wasLookingAround = previous.trackingWorld == TrackingWorld.GYRO
        val isLookingAround = next.trackingWorld == TrackingWorld.GYRO
        return when (action) {
            is ArEngineAction.WalkAroundStarted -> transform
            is ArEngineAction.WalkAroundEnded -> transform.shiftedBy(-action.stoodAt)
            is ArEngineAction.LifecyclePaused -> if (wasLookingAround) transform else SceneTransform()
            is ArEngineAction.LifecycleResumed -> if (isLookingAround) transform else SceneTransform()
            else -> SceneTransform()
        }
    }

    private fun ArEngineState.withBannerIfSaveWasInterrupted(interrupted: SurveyPurpose?): ArEngineState =
        if (interrupted == SurveyPurpose.SAVE_SPOT) {
            copy(bannerMessage = ScenePlacementText.spotNotSaved(SurveyProblem.ViewReset))
        } else {
            this
        }

    private fun problemOf(placement: ScenePlacement): SurveyProblem? =
        when (placement) {
            is ScenePlacement.NotAnchored -> placement.problem
            is ScenePlacement.Locating,
            is ScenePlacement.Placed,
            is ScenePlacement.Adjusted,
            is ScenePlacement.ShownHere,
            -> null
        }

    private fun locate(state: ArEngineState): ArEngineState =
        when (state.trackingWorld) {
            TrackingWorld.REPLAY ->
                settle(
                    state,
                    ScenePlacement.ShownHere(reason = ShownHereReason.SurveyFailed(SurveyProblem.Replaying)),
                )
            TrackingWorld.NONE,
            TrackingWorld.GYRO,
            TrackingWorld.ARCORE,
            -> {
                val hidden = settle(state, ScenePlacement.Locating)
                val idle =
                    hidden.copy(
                        sceneEditor =
                            hidden.sceneEditor.copy(selectedObjectId = null, activeTool = SceneTool.Inspect),
                        bannerMessage =
                            if (hidden.sceneEditor.activeTool == SceneTool.Inspect) {
                                hidden.bannerMessage
                            } else {
                                null
                            },
                    )
                startSurvey(idle, SurveyPurpose.FIND_SCENE)
            }
        }

    private fun reduceSaveSpot(state: ArEngineState): ArEngineState {
        val editor = state.sceneEditor
        if (editor.activeScene == null) return state
        return when (state.trackingWorld) {
            TrackingWorld.NONE ->
                state.copy(bannerMessage = ScenePlacementText.spotNotSaved(SurveyProblem.ViewReset))
            TrackingWorld.REPLAY ->
                state.copy(bannerMessage = ScenePlacementText.spotNotSaved(SurveyProblem.Replaying))
            TrackingWorld.GYRO,
            TrackingWorld.ARCORE,
            -> if (editor.survey == null) startSurvey(state, SurveyPurpose.SAVE_SPOT) else state
        }
    }

    private fun reduceMove(
        state: ArEngineState,
        action: ArEngineAction.MoveScene,
    ): ArEngineState {
        val editor = state.sceneEditor
        if (editor.activeScene == null) return state
        val step =
            when (action.direction) {
                SceneMoveDirection.LEFT -> Vec3(-MOVE_STEP_METERS, 0f, 0f)
                SceneMoveDirection.RIGHT -> Vec3(MOVE_STEP_METERS, 0f, 0f)
                SceneMoveDirection.NEARER -> Vec3(0f, 0f, MOVE_STEP_METERS)
                SceneMoveDirection.FURTHER -> Vec3(0f, 0f, -MOVE_STEP_METERS)
            }
        val moved = editor.placement.transform.shiftedBy(step.turnedClockwise(action.cameraFacing))
        return state.copy(sceneEditor = editor.copy(placement = editor.placement.adjusted(moved)))
    }

    private fun reduceSurveyFinished(
        state: ArEngineState,
        action: ArEngineAction.SurveyFinished,
    ): ArEngineState {
        val editor = state.sceneEditor
        val request = editor.survey?.takeIf { it.id == action.surveyId } ?: return state
        val scene = editor.activeScene ?: return state
        return when (val outcome = action.outcome) {
            is SurveyOutcome.Failed -> reduceSurveyFailed(state, request.purpose, outcome.problem)
            is SurveyOutcome.Measured -> {
                val north = DrawnNorth.from(outcome.survey.trueNorth, request.world, action.yawNudge)
                when (request.purpose) {
                    SurveyPurpose.FIND_SCENE ->
                        scene.anchor?.let { settle(state, placementFor(it, outcome.survey, north)) } ?: state
                    SurveyPurpose.SAVE_NEW_SCENE,
                    SurveyPurpose.SAVE_SPOT,
                    -> saveSpot(state, scene, request.purpose, outcome.survey, north, action.updatedAtEpochMs)
                }
            }
        }
    }

    private fun reduceSurveyFailed(
        state: ArEngineState,
        purpose: SurveyPurpose,
        problem: SurveyProblem,
    ): ArEngineState {
        val placement = state.sceneEditor.placement
        return when (purpose) {
            SurveyPurpose.FIND_SCENE ->
                settle(state, ScenePlacement.ShownHere(reason = ShownHereReason.SurveyFailed(problem)))
            SurveyPurpose.SAVE_NEW_SCENE ->
                settle(state, ScenePlacement.NotAnchored(transform = placement.transform, problem = problem))
            SurveyPurpose.SAVE_SPOT ->
                settle(state, placement).copy(bannerMessage = ScenePlacementText.spotNotSaved(problem))
        }
    }

    private fun placementFor(
        anchor: GeoAnchor,
        survey: WorldSurvey,
        north: DrawnNorth,
    ): ScenePlacement {
        val bearing = bearingTo(anchor.origin, survey)
        return if (bearing.distance > SceneAnchoring.MAX_PLACING_DISTANCE.toMeters()) {
            ScenePlacement.ShownHere(reason = ShownHereReason.TooFar(bearing))
        } else {
            ScenePlacement.Placed(
                transform = SceneAnchoring.place(anchor, survey, north),
                evidence = evidenceFor(SurveyPurpose.FIND_SCENE, bearing, survey),
            )
        }
    }

    private fun saveSpot(
        state: ArEngineState,
        scene: ArScene,
        purpose: SurveyPurpose,
        survey: WorldSurvey,
        north: DrawnNorth,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val anchored = SceneAnchoring.anchorAsDrawn(scene, state.sceneEditor.placement.transform, survey, north)
        val saved = anchored.scene.copy(updatedAtEpochMs = updatedAtEpochMs)
        val settled =
            settle(
                state,
                ScenePlacement.Placed(
                    transform = anchored.transform,
                    evidence = evidenceFor(purpose, bearingTo(anchored.origin, survey), survey),
                ),
            )
        return settled.copy(
            sceneEditor =
                settled.sceneEditor.copy(
                    activeScene = saved,
                    savedScenes = SceneStateReducer.upsertSavedScene(settled.sceneEditor.savedScenes, saved),
                ),
        )
    }

    private fun bearingTo(
        origin: GeoOrigin,
        survey: WorldSurvey,
    ): SceneBearing =
        SceneBearing(
            distance = survey.phone.distanceTo(origin),
            direction = survey.phone.offsetTo(origin).direction,
        )

    private fun evidenceFor(
        purpose: SurveyPurpose,
        bearing: SceneBearing,
        survey: WorldSurvey,
    ): PlacementEvidence =
        PlacementEvidence(
            purpose = purpose,
            bearing = bearing,
            accuracy = survey.phone.accuracyMeters,
            compassTrust = survey.compassTrust,
        )

    private fun settle(
        state: ArEngineState,
        placement: ScenePlacement,
    ): ArEngineState {
        val editor = state.sceneEditor
        val wasLocating = editor.placement is ScenePlacement.Locating
        val waitingAsset = (editor.activeTool as? SceneTool.Place)?.assetId?.takeIf { wasLocating }
        return state.copy(
            sceneEditor = editor.copy(placement = placement, survey = null),
            bannerMessage = waitingAsset?.let { ScenePlacementText.whereToTap(it, placement) } ?: state.bannerMessage,
        )
    }

    private fun startSurvey(
        state: ArEngineState,
        purpose: SurveyPurpose,
    ): ArEngineState {
        val id = state.sceneEditor.surveysStarted + 1
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    survey = SurveyRequest(id = id, purpose = purpose, world = state.trackingWorld),
                    surveysStarted = id,
                ),
        )
    }
}
