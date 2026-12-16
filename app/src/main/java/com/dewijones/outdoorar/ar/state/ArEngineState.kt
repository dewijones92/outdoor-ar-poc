package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.capture.TelemetrySummary
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneTransform
import com.dewijones.outdoorar.ar.scene.mesh.SceneRenderSnapshot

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

sealed interface SendState {
    data object Idle : SendState

    data object Uploading : SendState

    data class Sent(
        val destinationLabel: String,
        val detail: String,
    ) : SendState

    data class Failed(val reason: String) : SendState
}

sealed interface CapturePhase {
    data object Idle : CapturePhase

    data class Capturing(
        val startedAtEpochMs: Long,
        val includesArCoreMp4: Boolean,
    ) : CapturePhase

    data object Packing : CapturePhase

    data class Ready(
        val bundlePath: String,
        val fileName: String,
        val fileSizeBytes: Long,
        val includesMp4: Boolean,
        val summary: TelemetrySummary,
        val sendState: SendState = SendState.Idle,
    ) : CapturePhase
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

sealed interface SceneTool {
    data object Inspect : SceneTool

    data class Place(val assetId: AssetId) : SceneTool

    data object AlignOrigin : SceneTool
}

enum class SceneMoveDirection {
    LEFT,
    RIGHT,
    NEARER,
    FURTHER,
}

data class SceneEditorState(
    val activeScene: ArScene? = null,
    val savedScenes: List<ArScene> = emptyList(),
    val selectedObjectId: PlacedObjectId? = null,
    val activeTool: SceneTool = SceneTool.Inspect,
    val placement: ScenePlacement = ScenePlacement.NotAnchored(),
    val survey: SurveyRequest? = null,
    val surveysStarted: Int = 0,
) {
    val selectedObject: PlacedObject?
        get() = activeScene?.objects?.firstOrNull { it.id == selectedObjectId }

    val visibleObjects: List<PlacedObject>
        get() =
            when (placement) {
                is ScenePlacement.Locating -> emptyList()
                is ScenePlacement.NotAnchored,
                is ScenePlacement.Placed,
                is ScenePlacement.Adjusted,
                is ScenePlacement.ShownHere,
                -> activeScene?.objects.orEmpty()
            }

    val sceneToWorld: SceneTransform
        get() = placement.transform.turnedBy(activeScene?.calibrationHeading ?: Degrees.ZERO)

    fun toRenderSnapshot(): SceneRenderSnapshot =
        SceneRenderSnapshot(
            objects = visibleObjects,
            selectedObjectId = selectedObjectId,
            transform = sceneToWorld,
        )
}

enum class ControlDeckMode {
    EXPANDED,
    COMPACT,
    ;

    fun toggled(): ControlDeckMode =
        when (this) {
            EXPANDED -> COMPACT
            COMPACT -> EXPANDED
        }
}

data class ArEngineState(
    val sessionMode: ArSessionMode = ArSessionMode.Pure3DoF,
    val capturePhase: CapturePhase = CapturePhase.Idle,
    val sceneEditor: SceneEditorState = SceneEditorState(),
    val controlDeck: ControlDeckMode = ControlDeckMode.EXPANDED,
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

    val trackingWorld: TrackingWorld
        get() =
            if (isReplaying) {
                TrackingWorld.REPLAY
            } else {
                when (cameraOwner) {
                    CameraOwner.NONE -> TrackingWorld.NONE
                    CameraOwner.CAMERAX -> TrackingWorld.GYRO
                    CameraOwner.ARCORE -> TrackingWorld.ARCORE
                }
            }

    val isHybridSelected: Boolean
        get() = sessionMode !is ArSessionMode.Pure3DoF

    val isRecording: Boolean
        get() = (sessionMode as? ArSessionMode.ArCoreLive)?.recording is RecordingPhase.Recording

    val isReplaying: Boolean
        get() = sessionMode is ArSessionMode.ArCoreReplay

    val isFieldCapturing: Boolean
        get() = capturePhase is CapturePhase.Capturing

    val canRecord: Boolean
        get() {
            val live = sessionMode as? ArSessionMode.ArCoreLive ?: return false
            return live.hardware is ArCoreHardwarePhase.Active
        }

    companion object {
        const val DEFAULT_TEXTURE_LABEL = "Garden Sample 360"
    }
}
