package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneTransform

internal object SceneStateReducer {
    fun reduce(
        state: ArEngineState,
        action: ArEngineAction.Scene,
    ): ArEngineState =
        when (action) {
            is ArEngineAction.ScenesLoaded -> reduceScenesLoaded(state, action.scenes)
            is ArEngineAction.OpenScene -> ScenePlacementReducer.placeOpenedScene(activate(state, action.scene))
            is ArEngineAction.SceneCreated -> ScenePlacementReducer.anchorNewScene(activate(state, action.scene))
            is ArEngineAction.SceneRenamed -> reduceSceneRenamed(state, action.scene)
            is ArEngineAction.CloseScene ->
                state.copy(
                    sceneEditor =
                        state.sceneEditor.copy(
                            activeScene = null,
                            selectedObjectId = null,
                            activeTool = SceneTool.Inspect,
                            placement = ScenePlacement.NotAnchored(),
                            survey = null,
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
            is ArEngineAction.SetSceneTool -> selectTool(state, action.tool)
            is ArEngineAction.AddPlacedObject -> reduceAddObject(state, action.placedObject, action.updatedAtEpochMs)
            is ArEngineAction.UpdatePlacedObject ->
                reduceUpdateObject(state, action.placedObject, action.updatedAtEpochMs)
            is ArEngineAction.DuplicateSelectedObject ->
                reduceDuplicateSelected(state, action.newObjectId, action.updatedAtEpochMs)
            is ArEngineAction.DeleteSelectedObject -> reduceDeleteSelected(state, action.updatedAtEpochMs)
            is ArEngineAction.NudgeCalibrationHeading ->
                reduceNudgeHeading(state, action.delta, action.updatedAtEpochMs)
        }

    private fun activate(
        state: ArEngineState,
        scene: ArScene,
    ): ArEngineState =
        state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = scene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, scene),
                    selectedObjectId = null,
                    activeTool = SceneTool.Inspect,
                ),
            controlDeck = ControlDeckMode.COMPACT,
            bannerMessage = "Scene active: ${scene.name}",
        )

    private fun reduceSceneRenamed(
        state: ArEngineState,
        scene: ArScene,
    ): ArEngineState {
        val editor = state.sceneEditor
        if (editor.savedScenes.none { it.id == scene.id }) return state
        return state.copy(
            sceneEditor =
                editor.copy(
                    activeScene = if (editor.activeScene?.id == scene.id) scene else editor.activeScene,
                    savedScenes = upsertSavedScene(editor.savedScenes, scene),
                ),
        )
    }

    private fun selectTool(
        state: ArEngineState,
        tool: SceneTool,
    ): ArEngineState =
        state.copy(
            sceneEditor = state.sceneEditor.copy(activeTool = tool),
            controlDeck =
                when (tool) {
                    is SceneTool.Place -> ControlDeckMode.COMPACT
                    is SceneTool.Inspect,
                    is SceneTool.AlignOrigin,
                    -> state.controlDeck
                },
            bannerMessage =
                when (tool) {
                    is SceneTool.Inspect -> null
                    is SceneTool.Place -> ScenePlacementText.whereToTap(tool.assetId, state.sceneEditor.placement)
                    is SceneTool.AlignOrigin -> "Drag horizontally to align scene heading"
                },
        )

    private fun reduceScenesLoaded(
        state: ArEngineState,
        scenes: List<ArScene>,
    ): ArEngineState {
        val currentActive = state.sceneEditor.activeScene
        val refreshedActive =
            currentActive?.let { active ->
                val fromDisk = scenes.firstOrNull { it.id == active.id } ?: return@let null
                if (active.updatedAtEpochMs > fromDisk.updatedAtEpochMs) active else fromDisk
            }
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
                    placement =
                        if (refreshedActive == null) {
                            ScenePlacement.NotAnchored()
                        } else {
                            state.sceneEditor.placement
                        },
                    survey = if (refreshedActive == null) null else state.sceneEditor.survey,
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
        val current = scene.objects.firstOrNull { it.id == placedObject.id } ?: return state
        val updated = keptInPlace(current, placedObject, state.sceneEditor.sceneToWorld)
        val updatedScene =
            scene.copy(
                updatedAtEpochMs = updatedAtEpochMs,
                objects = scene.objects.map { if (it.id == updated.id) updated else it },
            )
        return state.copy(
            sceneEditor =
                state.sceneEditor.copy(
                    activeScene = updatedScene,
                    savedScenes = upsertSavedScene(state.sceneEditor.savedScenes, updatedScene),
                ),
        )
    }

    private fun keptInPlace(
        before: PlacedObject,
        after: PlacedObject,
        transform: SceneTransform,
    ): PlacedObject {
        if (before.anchorKind == after.anchorKind) return after
        val world = transform.toWorld(after.position, before.anchorKind)
        val turn = transform.headingFor(before.anchorKind) - transform.headingFor(after.anchorKind)
        return after.copy(
            position = transform.toLocal(world, after.anchorKind),
            yaw = (after.yaw + turn).normalizedSigned(),
        )
    }

    private fun reduceDuplicateSelected(
        state: ArEngineState,
        newObjectId: PlacedObjectId,
        updatedAtEpochMs: Long,
    ): ArEngineState {
        val scene = state.sceneEditor.activeScene ?: return state
        val selected = state.sceneEditor.selectedObject ?: return state
        val copy =
            selected.copy(
                id = newObjectId,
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
        if (delta == com.dewijones.outdoorar.ar.math.Degrees.ZERO) return state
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
                    placement = state.sceneEditor.placement.adjusted(),
                ),
        )
    }

    fun upsertSavedScene(
        saved: List<ArScene>,
        scene: ArScene,
    ): List<ArScene> = listOf(scene) + saved.filterNot { it.id == scene.id }
}
