package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.capture.TelemetrySummary
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId

sealed interface ArEngineAction {
    sealed interface Session : ArEngineAction

    sealed interface Recording : ArEngineAction

    sealed interface Capture : ArEngineAction

    sealed interface Scene : ArEngineAction

    sealed interface Placement : ArEngineAction

    sealed interface Ui : ArEngineAction

    data object LifecycleResumed : Session

    data object LifecyclePaused : Session

    data object SelectPure3DoF : Session

    data object SelectArCoreLive : Session

    data class StartReplayRequested(
        val datasetUri: String,
    ) : Session

    data object ExitReplayRequested : Session

    data object ArCoreSessionResumed : Session

    data class ArCoreSessionFailed(
        val reason: String,
    ) : Session

    data object WalkAroundStarted : Session

    data class WalkAroundEnded(
        val stoodAt: Vec3,
    ) : Session

    data class ReplayStarted(
        val datasetLabel: String,
    ) : Session

    data class ReplayFinished(
        val datasetLabel: String,
    ) : Session

    data class ReplayFailed(
        val reason: String,
    ) : Session

    data class RecordingStarted(
        val datasetName: String,
    ) : Recording

    data class RecordingStopped(
        val savedDatasetName: String?,
    ) : Recording

    data class RecordingFailed(
        val reason: String,
    ) : Recording

    data class CaptureStarted(
        val startedAtEpochMs: Long,
        val includesArCoreMp4: Boolean,
    ) : Capture

    data object CaptureStopRequested : Capture

    data class CapturePacked(
        val bundlePath: String,
        val fileName: String,
        val fileSizeBytes: Long,
        val includesMp4: Boolean,
        val summary: TelemetrySummary,
    ) : Capture

    data class CaptureFailed(
        val reason: String,
    ) : Capture

    data object SendStarted : Capture

    data class SendSucceeded(
        val destinationLabel: String,
        val detail: String,
    ) : Capture

    data class SendFailed(
        val reason: String,
    ) : Capture

    data object DismissCaptureSheet : Capture

    data class ScenesLoaded(
        val scenes: List<ArScene>,
    ) : Scene

    data class OpenScene(
        val scene: ArScene,
    ) : Scene

    data class SceneCreated(
        val scene: ArScene,
    ) : Scene

    data class SceneRenamed(
        val scene: ArScene,
    ) : Scene

    data object CloseScene : Scene

    data class SelectObject(
        val objectId: PlacedObjectId?,
    ) : Scene

    data class SetSceneTool(
        val tool: SceneTool,
    ) : Scene

    data class AddPlacedObject(
        val placedObject: PlacedObject,
        val updatedAtEpochMs: Long,
    ) : Scene

    data class UpdatePlacedObject(
        val placedObject: PlacedObject,
        val updatedAtEpochMs: Long,
    ) : Scene

    data class DuplicateSelectedObject(
        val newObjectId: PlacedObjectId,
        val updatedAtEpochMs: Long,
    ) : Scene

    data class DeleteSelectedObject(
        val updatedAtEpochMs: Long,
    ) : Scene

    data class NudgeCalibrationHeading(
        val delta: Degrees,
        val updatedAtEpochMs: Long,
    ) : Scene

    data object LocateScene : Placement

    data object SaveSceneSpot : Placement

    data class MoveScene(
        val direction: SceneMoveDirection,
        val cameraFacing: Degrees,
    ) : Placement

    data class SurveyFinished(
        val surveyId: Int,
        val outcome: SurveyOutcome,
        val yawNudge: Degrees,
        val updatedAtEpochMs: Long,
    ) : Placement

    data class SetOpacity(
        val opacity: Opacity,
    ) : Ui

    data object ToggleControlDeck : Ui

    data class TextureLoaded(
        val label: String,
        val isCustom: Boolean,
    ) : Ui

    data class TextureLoadFailed(
        val reason: String,
    ) : Ui
}

object ArEngineReducer {
    fun reduce(
        state: ArEngineState,
        action: ArEngineAction,
    ): ArEngineState {
        val next =
            when (action) {
                is ArEngineAction.Session -> reduceSession(state, action)
                is ArEngineAction.Recording -> reduceRecording(state, action)
                is ArEngineAction.Capture -> reduceCapture(state, action)
                is ArEngineAction.Scene -> SceneStateReducer.reduce(state, action)
                is ArEngineAction.Placement -> ScenePlacementReducer.reduce(state, action)
                is ArEngineAction.Ui -> reduceUi(state, action)
            }
        return ScenePlacementReducer.followWorld(previous = state, next = next, action = action)
    }

    private fun reduceSession(
        state: ArEngineState,
        action: ArEngineAction.Session,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.LifecycleResumed -> state.copy(isLifecycleResumed = true)
            is ArEngineAction.LifecyclePaused -> reduceLifecyclePaused(state)
            is ArEngineAction.SelectPure3DoF ->
                state.copy(sessionMode = ArSessionMode.Pure3DoF, bannerMessage = null)
            is ArEngineAction.SelectArCoreLive -> reduceSelectArCoreLive(state)
            is ArEngineAction.StartReplayRequested ->
                state.copy(
                    sessionMode = ArSessionMode.ArCoreReplay(datasetUri = action.datasetUri),
                    bannerMessage = null,
                )
            is ArEngineAction.ExitReplayRequested ->
                state.copy(
                    sessionMode = ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Acquiring, RecordingPhase.Idle),
                    bannerMessage = null,
                )
            is ArEngineAction.ArCoreSessionResumed -> reduceArCoreSessionResumed(state)
            is ArEngineAction.ArCoreSessionFailed -> reduceArCoreSessionFailed(state, action.reason)
            is ArEngineAction.WalkAroundStarted ->
                state.copy(sessionMode = ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Active, RecordingPhase.Idle))
            is ArEngineAction.WalkAroundEnded -> state.copy(sessionMode = ArSessionMode.Pure3DoF)
            is ArEngineAction.ReplayStarted -> reduceReplayStarted(state, action.datasetLabel)
            is ArEngineAction.ReplayFinished -> reduceReplayFinished(state, action.datasetLabel)
            is ArEngineAction.ReplayFailed ->
                state.copy(
                    sessionMode =
                        ArSessionMode.ArCoreLive(
                            hardware = ArCoreHardwarePhase.FallbackToCameraX,
                            recording = RecordingPhase.Idle,
                        ),
                    bannerMessage = action.reason,
                )
        }

    private fun reduceRecording(
        state: ArEngineState,
        action: ArEngineAction.Recording,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.RecordingStarted -> reduceRecordingStarted(state, action.datasetName)
            is ArEngineAction.RecordingStopped -> reduceRecordingStopped(state, action.savedDatasetName)
            is ArEngineAction.RecordingFailed -> reduceRecordingFailed(state, action.reason)
        }

    private fun reduceCapture(
        state: ArEngineState,
        action: ArEngineAction.Capture,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.CaptureStarted ->
                if (state.capturePhase is CapturePhase.Idle && !state.isReplaying) {
                    state.copy(
                        capturePhase =
                            CapturePhase.Capturing(
                                startedAtEpochMs = action.startedAtEpochMs,
                                includesArCoreMp4 = action.includesArCoreMp4,
                            ),
                        bannerMessage =
                            if (action.includesArCoreMp4) {
                                "Capturing telemetry + ARCore MP4"
                            } else {
                                "Capturing 3DoF telemetry"
                            },
                    )
                } else {
                    state
                }
            is ArEngineAction.CaptureStopRequested ->
                if (state.capturePhase is CapturePhase.Capturing) {
                    state.copy(
                        capturePhase = CapturePhase.Packing,
                        bannerMessage = "Packing field capture bundle...",
                    )
                } else {
                    state
                }
            is ArEngineAction.CapturePacked ->
                state.copy(
                    capturePhase =
                        CapturePhase.Ready(
                            bundlePath = action.bundlePath,
                            fileName = action.fileName,
                            fileSizeBytes = action.fileSizeBytes,
                            includesMp4 = action.includesMp4,
                            summary = action.summary,
                            sendState = SendState.Idle,
                        ),
                    bannerMessage = "Capture ready: ${action.fileName}",
                )
            is ArEngineAction.CaptureFailed ->
                state.copy(
                    capturePhase = CapturePhase.Idle,
                    bannerMessage = action.reason,
                )
            is ArEngineAction.SendStarted -> reduceSendStarted(state)
            is ArEngineAction.SendSucceeded ->
                reduceSendResult(
                    state = state,
                    sendState = SendState.Sent(action.destinationLabel, action.detail),
                    banner = "Sent via ${action.destinationLabel}",
                )
            is ArEngineAction.SendFailed ->
                reduceSendResult(
                    state = state,
                    sendState = SendState.Failed(action.reason),
                    banner = action.reason,
                )
            is ArEngineAction.DismissCaptureSheet ->
                state.copy(
                    capturePhase = CapturePhase.Idle,
                    bannerMessage = null,
                )
        }

    private fun reduceUi(
        state: ArEngineState,
        action: ArEngineAction.Ui,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.SetOpacity -> state.copy(opacity = action.opacity)
            is ArEngineAction.ToggleControlDeck -> state.copy(controlDeck = state.controlDeck.toggled())
            is ArEngineAction.TextureLoaded ->
                state.copy(
                    textureLabel = action.label,
                    isCustomTexture = action.isCustom,
                    bannerMessage = null,
                )
            is ArEngineAction.TextureLoadFailed -> state.copy(bannerMessage = action.reason)
        }

    private fun reduceSendStarted(state: ArEngineState): ArEngineState {
        val ready = state.capturePhase as? CapturePhase.Ready ?: return state
        return state.copy(
            capturePhase = ready.copy(sendState = SendState.Uploading),
            bannerMessage = "Uploading capture bundle...",
        )
    }

    private fun reduceSendResult(
        state: ArEngineState,
        sendState: SendState,
        banner: String,
    ): ArEngineState {
        val ready = state.capturePhase as? CapturePhase.Ready ?: return state
        return state.copy(
            capturePhase = ready.copy(sendState = sendState),
            bannerMessage = banner,
        )
    }

    private fun reduceArCoreSessionFailed(
        state: ArEngineState,
        reason: String,
    ): ArEngineState =
        state.copy(
            sessionMode =
                if (state.sessionMode is ArSessionMode.ArCoreLive) {
                    ArSessionMode.ArCoreLive(ArCoreHardwarePhase.FallbackToCameraX, RecordingPhase.Idle)
                } else {
                    state.sessionMode
                },
            bannerMessage = reason,
        )

    private fun reduceLifecyclePaused(state: ArEngineState): ArEngineState {
        val pausedMode =
            when (val mode = state.sessionMode) {
                is ArSessionMode.Pure3DoF -> ArSessionMode.Pure3DoF
                is ArSessionMode.ArCoreLive ->
                    ArSessionMode.ArCoreLive(
                        hardware = ArCoreHardwarePhase.Acquiring,
                        recording = RecordingPhase.Idle,
                    )
                is ArSessionMode.ArCoreReplay ->
                    ArSessionMode.ArCoreReplay(
                        datasetUri = mode.datasetUri,
                        playback = PlaybackPhase.Starting,
                    )
            }
        val nextCapture =
            if (state.capturePhase is CapturePhase.Capturing) {
                CapturePhase.Idle
            } else {
                state.capturePhase
            }
        return state.copy(
            sessionMode = pausedMode,
            capturePhase = nextCapture,
            isLifecycleResumed = false,
        )
    }

    private fun reduceSelectArCoreLive(state: ArEngineState): ArEngineState {
        val existingLive = state.sessionMode as? ArSessionMode.ArCoreLive
        if (existingLive != null && existingLive.hardware !is ArCoreHardwarePhase.FallbackToCameraX) {
            return state
        }
        return state.copy(
            sessionMode = ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Acquiring, RecordingPhase.Idle),
            bannerMessage = null,
        )
    }

    private fun reduceArCoreSessionResumed(state: ArEngineState): ArEngineState {
        if (state.sessionMode !is ArSessionMode.ArCoreLive) return state
        return state.copy(
            sessionMode = ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Active, RecordingPhase.Idle),
            bannerMessage = null,
        )
    }

    private fun reduceReplayStarted(
        state: ArEngineState,
        datasetLabel: String,
    ): ArEngineState {
        val current = state.sessionMode as? ArSessionMode.ArCoreReplay ?: return state
        return state.copy(
            sessionMode = current.copy(playback = PlaybackPhase.Playing(datasetLabel)),
            bannerMessage = "Replaying $datasetLabel",
        )
    }

    private fun reduceReplayFinished(
        state: ArEngineState,
        datasetLabel: String,
    ): ArEngineState {
        val current = state.sessionMode as? ArSessionMode.ArCoreReplay ?: return state
        return state.copy(
            sessionMode = current.copy(playback = PlaybackPhase.Finished(datasetLabel)),
            bannerMessage = "Replay finished ($datasetLabel)",
        )
    }

    private fun reduceRecordingStarted(
        state: ArEngineState,
        datasetName: String,
    ): ArEngineState {
        // Recording is only legal when ArCoreLive hardware is Active, never in Pure3DoF, Replay, or Fallback.
        val live = state.sessionMode as? ArSessionMode.ArCoreLive ?: return state
        if (live.hardware !is ArCoreHardwarePhase.Active) return state
        return state.copy(
            sessionMode = live.copy(recording = RecordingPhase.Recording(datasetName)),
            bannerMessage = "Recording $datasetName",
        )
    }

    private fun reduceRecordingStopped(
        state: ArEngineState,
        savedDatasetName: String?,
    ): ArEngineState {
        val live = state.sessionMode as? ArSessionMode.ArCoreLive ?: return state
        val message =
            if (savedDatasetName != null) {
                "Saved dataset $savedDatasetName"
            } else {
                "Recording stopped"
            }
        return state.copy(
            sessionMode = live.copy(recording = RecordingPhase.Idle),
            bannerMessage = message,
        )
    }

    private fun reduceRecordingFailed(
        state: ArEngineState,
        reason: String,
    ): ArEngineState {
        val live = state.sessionMode as? ArSessionMode.ArCoreLive
        return state.copy(
            sessionMode = live?.copy(recording = RecordingPhase.Idle) ?: state.sessionMode,
            bannerMessage = reason,
        )
    }
}
