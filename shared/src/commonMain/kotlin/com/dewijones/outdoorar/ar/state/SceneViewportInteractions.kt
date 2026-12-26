package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDrag
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDragger
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker

object SceneViewportInteractions {
    const val YAW_NUDGE_DEGREES_PER_PIXEL = 0.18f

    fun handleHorizontalDrag(
        dragAmountPx: Float,
        degreesPerPixel: Float,
        activeTool: SceneTool,
        nowEpochMs: Long,
        onYawNudge: (Degrees) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        val delta = Degrees(dragAmountPx * degreesPerPixel)
        if (activeTool is SceneTool.AlignOrigin) {
            dispatch(ArEngineAction.NudgeCalibrationHeading(delta, nowEpochMs))
        } else {
            onYawNudge(delta)
        }
    }

    fun toggleAlignTool(
        activeTool: SceneTool,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        val next = if (activeTool is SceneTool.AlignOrigin) SceneTool.Inspect else SceneTool.AlignOrigin
        dispatch(ArEngineAction.SetSceneTool(next))
    }

    fun grabObject(
        editor: SceneEditorState,
        rays: ViewportRays,
    ): SceneObjectDrag? =
        when (editor.activeTool) {
            is SceneTool.Inspect ->
                SceneObjectDragger.grab(
                    rays = rays,
                    objects = editor.visibleObjects,
                    transform = editor.sceneToWorld,
                )
            is SceneTool.Place,
            is SceneTool.AlignOrigin,
            -> null
        }

    fun moveScene(
        direction: SceneMoveDirection,
        camera: ViewportCamera?,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        if (camera == null) return
        dispatch(ArEngineAction.MoveScene(direction = direction, cameraFacing = camera.groundFacing()))
    }

    fun handleObjectDrag(
        editor: SceneEditorState,
        drag: SceneObjectDrag,
        rays: ViewportRays,
        nowEpochMs: Long,
        dispatch: (ArEngineAction) -> Unit,
        ground: GroundReference = GroundReference.BelowCamera,
    ): SceneObjectDrag {
        val current = editor.visibleObjects.firstOrNull { it.id == drag.objectId } ?: return drag
        val step = SceneObjectDragger.step(drag, current, rays, editor.sceneToWorld, ground)
        step.position?.let { moved ->
            dispatch(ArEngineAction.UpdatePlacedObject(current.copy(position = moved), nowEpochMs))
        }
        return step.drag
    }

    fun handleViewportTap(
        editor: SceneEditorState,
        rays: ViewportRays,
        nowEpochMs: Long,
        dispatch: (ArEngineAction) -> Unit,
        ground: GroundReference = GroundReference.BelowCamera,
    ) {
        if (editor.activeScene == null || editor.placement is ScenePlacement.Locating) return
        when (val tool = editor.activeTool) {
            is SceneTool.Place -> {
                val placementPos =
                    SceneRayPicker.computePlacementPosition(
                        rays = rays,
                        anchorKind = tool.assetId.defaultAnchorKind,
                        transform = editor.sceneToWorld,
                        ground = ground,
                    )
                val placed =
                    PlacedObject(
                        id = PlacedObjectId.random(),
                        assetId = tool.assetId,
                        position = placementPos,
                        anchorKind = tool.assetId.defaultAnchorKind,
                    )
                dispatch(ArEngineAction.AddPlacedObject(placed, nowEpochMs))
            }
            is SceneTool.Inspect -> {
                val hitId =
                    SceneRayPicker.pickObject(
                        rays = rays,
                        objects = editor.visibleObjects,
                        transform = editor.sceneToWorld,
                    )
                dispatch(ArEngineAction.SelectObject(hitId))
            }
            is SceneTool.AlignOrigin -> dispatch(ArEngineAction.SetSceneTool(SceneTool.Inspect))
        }
    }
}
