package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.math.Opacity

sealed interface ArCoreHardwarePhase {
    data object Acquiring : ArCoreHardwarePhase

    data object Active : ArCoreHardwarePhase

    data object FallbackToCameraX : ArCoreHardwarePhase
}

sealed interface RecordingPhase {
    data object Idle : RecordingPhase

    data class Recording(val datasetName: String) : RecordingPhase
}

sealed interface PlaybackPhase {
    data object Starting : PlaybackPhase

    data class Playing(val datasetLabel: String) : PlaybackPhase

    data class Finished(val datasetLabel: String) : PlaybackPhase
}

sealed interface ArSessionMode {
    data object Pure3DoF : ArSessionMode

    data class ArCoreLive(
        val hardware: ArCoreHardwarePhase = ArCoreHardwarePhase.Acquiring,
        val recording: RecordingPhase = RecordingPhase.Idle,
    ) : ArSessionMode

    data class ArCoreReplay(
        val datasetUri: String,
        val playback: PlaybackPhase = PlaybackPhase.Starting,
    ) : ArSessionMode
}

enum class CameraOwner {
    NONE,
    CAMERAX,
    ARCORE,
}

data class ArEngineState(
    val sessionMode: ArSessionMode = ArSessionMode.Pure3DoF,
    val isLifecycleResumed: Boolean = false,
    val opacity: Opacity = Opacity.DEFAULT,
    val textureLabel: String = DEFAULT_TEXTURE_LABEL,
    val isCustomTexture: Boolean = false,
    val bannerMessage: String? = null,
) {
    val cameraOwner: CameraOwner
        get() {
            if (!isLifecycleResumed) return CameraOwner.NONE
            return when (val mode = sessionMode) {
                is ArSessionMode.Pure3DoF -> CameraOwner.CAMERAX
                is ArSessionMode.ArCoreLive ->
                    when (mode.hardware) {
                        is ArCoreHardwarePhase.Acquiring -> CameraOwner.NONE
                        is ArCoreHardwarePhase.Active -> CameraOwner.ARCORE
                        is ArCoreHardwarePhase.FallbackToCameraX -> CameraOwner.CAMERAX
                    }
                is ArSessionMode.ArCoreReplay ->
                    when (mode.playback) {
                        is PlaybackPhase.Starting -> CameraOwner.NONE
                        is PlaybackPhase.Playing,
                        is PlaybackPhase.Finished,
                        -> CameraOwner.ARCORE
                    }
            }
        }

    val isHybridSelected: Boolean
        get() = sessionMode !is ArSessionMode.Pure3DoF

    val isRecording: Boolean
        get() = (sessionMode as? ArSessionMode.ArCoreLive)?.recording is RecordingPhase.Recording

    val isReplaying: Boolean
        get() = sessionMode is ArSessionMode.ArCoreReplay

    val canRecord: Boolean
        get() {
            val live = sessionMode as? ArSessionMode.ArCoreLive ?: return false
            return live.hardware is ArCoreHardwarePhase.Active
        }

    companion object {
        const val DEFAULT_TEXTURE_LABEL = "Garden Sample 360"
    }
}
