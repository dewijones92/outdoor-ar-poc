package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.math.Opacity

sealed interface ArEngineAction {
    data object LifecycleResumed : ArEngineAction

    data object LifecyclePaused : ArEngineAction

    data object SelectPure3DoF : ArEngineAction

    data object SelectArCoreLive : ArEngineAction

    data class StartReplayRequested(
        val datasetUri: String,
    ) : ArEngineAction

    data object ExitReplayRequested : ArEngineAction

    data object ArCoreSessionResumed : ArEngineAction

    data class ArCoreSessionFailed(
        val reason: String,
    ) : ArEngineAction

    data class ReplayStarted(
        val datasetLabel: String,
    ) : ArEngineAction

    data class ReplayFinished(
        val datasetLabel: String,
    ) : ArEngineAction

    data class ReplayFailed(
        val reason: String,
    ) : ArEngineAction

    data class RecordingStarted(
        val datasetName: String,
    ) : ArEngineAction

    data class RecordingStopped(
        val savedDatasetName: String?,
    ) : ArEngineAction

    data class RecordingFailed(
        val reason: String,
    ) : ArEngineAction

    data class SetOpacity(
        val opacity: Opacity,
    ) : ArEngineAction

    data class TextureLoaded(
        val label: String,
        val isCustom: Boolean,
    ) : ArEngineAction

    data class TextureLoadFailed(
        val reason: String,
    ) : ArEngineAction
}

object ArEngineReducer {
    fun reduce(
        state: ArEngineState,
        action: ArEngineAction,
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
            else -> reduceSecondaryAction(state, action)
        }

    private fun reduceSecondaryAction(
        state: ArEngineState,
        action: ArEngineAction,
    ): ArEngineState =
        when (action) {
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
            is ArEngineAction.RecordingStarted -> reduceRecordingStarted(state, action.datasetName)
            is ArEngineAction.RecordingStopped -> reduceRecordingStopped(state, action.savedDatasetName)
            is ArEngineAction.RecordingFailed -> reduceRecordingFailed(state, action.reason)
            is ArEngineAction.SetOpacity -> state.copy(opacity = action.opacity)
            is ArEngineAction.TextureLoaded ->
                state.copy(
                    textureLabel = action.label,
                    isCustomTexture = action.isCustom,
                    bannerMessage = null,
                )
            is ArEngineAction.TextureLoadFailed -> state.copy(bannerMessage = action.reason)
            else -> state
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
        return state.copy(
            sessionMode = pausedMode,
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
