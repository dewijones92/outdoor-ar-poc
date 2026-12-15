package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import java.util.UUID

internal object SceneStateReducer {
    fun reduce(
        state: ArEngineState,
        action: ArEngineAction.Scene,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.ScenesLoaded -> reduceScenesLoaded(state, action.scenes)
            is ArEngineAction.OpenScene ->
                state.copy(
                    sceneEditor =
                        state.sceneEditor.copy(
                            activeScene = action.scene,
                            savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, action.scene),
                            selectedObjectId = null,
                            activeTool = SceneTool.Inspect,
                        ),
                    controlDeck = ControlDeckMode.COMPACT,
                    bannerMessage = "Scene active: ${action.scene.name}",
                )
            is ArEngineAction.CloseScene ->
                state.copy(
                    sceneEditor =
                        state.sceneEditor.copy(
                            activeScene = null,
                            selectedObjectId = null,
                            activeTool = SceneTool.Inspect,
                        ),
                    controlDeck = ControlDeckMode.EXPANDED,
                    bannerMessage = null,
                )
            is ArEngineAction.SelectObject ->
                state.copy(
                    sceneEditor =
                        state.sceneEditor.copy(
                            selectedObjectId = action.objectId,
                            activeTool = SceneTool.Inspect,
                        ),
                )
            is ArEngineAction.SetSceneTool ->
                state.copy(
                    sceneEditor = state.sceneEditor.copy(activeTool = action.tool),
                    controlDeck =
                        when (action.tool) {
                            is SceneTool.Place -> ControlDeckMode.COMPACT
                            is SceneTool.Inspect,
                            is SceneTool.AlignOrigin,
                            -> state.controlDeck
                        },
                    bannerMessage =
                        when (val tool = action.tool) {
                            is SceneTool.Inspect -> null
                            is SceneTool.Place -> "Tap where you want the ${tool.assetId.displayName}"
                            is SceneTool.AlignOrigin -> "Drag horizontally to align scene heading"
                        },
                )
            is ArEngineAction.AddPlacedObject -> reduceAddObject(state, action.placedObject, action.updatedAtEpochMs)
            is ArEngineAction.UpdatePlacedObject ->
                reduceUpdateObject(state, action.placedObject, action.updatedAtEpochMs)
            is ArEngineAction.DuplicateSelectedObject ->
                reduceDuplicateSelected(state, action.newObjectId, action.updatedAtEpochMs)
            is ArEngineAction.DeleteSelectedObject -> reduceDeleteSelected(state, action.updatedAtEpochMs)
            is ArEngineAction.NudgeCalibrationHeading ->
                reduceNudgeHeading(state, action.delta, action.updatedAtEpochMs)
        }

    private fun reduceScenesLoaded(
        state: ArEngineState,
        scenes: List<ArScene>,
    ): ArEngineState {
        val currentActive = state.sceneEditor.activeScene
        val refreshedActive = currentActive?.let { active -> scenes.firstOrNull { it.id == active.id } }
        val nextSelected =
            if (refreshedActive != null &&
                refreshedActive.objects.any { it.id == state.sceneEditor.selectedObjectId }
            ) {
                state.sceneEditor.selectedObjectId
            } else {
                null
            }
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = refreshedActive,
                    savedScenes = scenes,
                    selectedObjectId = nextSelected,
                ),
        )
    }

    private fun reduceAddObject(
        state: ArEngineState,
        placedObject: PlacedObject,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        val updatedScene =
            scene.copy(
                updatedAtEpochMs = updatedAtEpochMs,
                objects = scene.objects + placedObject,
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                    selectedObjectId = placedObject.id,
                    activeTool = SceneTool.Inspect,
                ),
            bannerMessage = "Placed ${placedObject.assetId.displayName}. Drag it to move it.",
        )
    }

    private fun reduceUpdateObject(
        state: ArEngineState,
        placedObject: PlacedObject,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        if (scene.objects.none { it.id == placedObject.id }) return state
        val updatedScene =
            scene.copy(
                updatedAtEpochMs = updatedAtEpochMs,
                objects = scene.objects.map { if (it.id == placedObject.id) placedObject else it },
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                ),
        )
    }

    private fun reduceDuplicateSelected(
        state: ArEngineState,
        newObjectId: PlacedObjectId?,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        val selected = state.sceneEditor.selectedObject ?: return state
        val duplicateId = newObjectId ?: PlacedObjectId("obj_${UUID.randomUUID().toString().take(8)}")
        val copy =
            selected.copy(
                id = duplicateId,
                position = selected.position.translated(dx = 0.6f),
            )
        val updatedScene =
            scene.copy(
                updatedAtEpochMs = updatedAtEpochMs,
                objects = scene.objects + copy,
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                    selectedObjectId = copy.id,
                ),
            bannerMessage = "Duplicated ${selected.assetId.displayName}",
        )
    }

    private fun reduceDeleteSelected(
        state: ArEngineState,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        val selectedId = state.sceneEditor.selectedObjectId ?: return state
        val updatedScene =
            scene.copy(
                updatedAtEpochMs = updatedAtEpochMs,
                objects = scene.objects.filterNot { it.id == selectedId },
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                    selectedObjectId = null,
                ),
            bannerMessage = "Deleted object",
        )
    }

    private fun reduceNudgeHeading(
        state: ArEngineState,
        delta: com.dewijones.outdoorar.ar.math.Degrees,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        val updatedScene =
            scene.copy(
                calibrationHeading = (scene.calibrationHeading + delta).normalizedSigned(),
                updatedAtEpochMs = updatedAtEpochMs,
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                ),
        )
    }

    private fun upsertSavedScene(
        saved: List<ArScene>,
        scene: ArScene,
    ): List<ArScene> = listOf(scene) + saved.filterNot { it.id == scene.id }
}
