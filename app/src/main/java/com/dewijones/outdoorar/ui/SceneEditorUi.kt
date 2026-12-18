package com.dewijones.outdoorar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetCategory
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.PositiveScale
import com.dewijones.outdoorar.ar.scene.SceneRepository
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDrag
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDragger
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.SceneEditorState
import com.dewijones.outdoorar.ar.state.SceneMoveDirection
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import com.dewijones.outdoorar.ar.state.SceneTool
import java.util.Locale

data class SceneDialogState(
    val showScenesDialog: Boolean,
    val showAssetPickerDialog: Boolean,
    val currentGeoOrigin: GeoOrigin?,
)

data class SceneSpotActions(
    val onMove: (SceneMoveDirection) -> Unit,
    val onLocateAgain: () -> Unit,
    val onSaveSpot: () -> Unit,
)

object SceneViewportInteractions {
    fun handleHorizontalDrag(
        dragAmountPx: Float,
        degreesPerPixel: Float,
        activeTool: SceneTool,
        onYawNudge: (Degrees) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        val delta = Degrees(dragAmountPx * degreesPerPixel)
        if (activeTool is SceneTool.AlignOrigin) {
            dispatch(ArEngineAction.NudgeCalibrationHeading(delta, System.currentTimeMillis()))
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
        dispatch: (ArEngineAction) -> Unit,
    ): SceneObjectDrag {
        val current = editor.visibleObjects.firstOrNull { it.id == drag.objectId } ?: return drag
        val step = SceneObjectDragger.step(drag, current, rays, editor.sceneToWorld)
        step.position?.let { moved ->
            dispatch(ArEngineAction.UpdatePlacedObject(current.copy(position = moved), System.currentTimeMillis()))
        }
        return step.drag
    }

    fun handleViewportTap(
        editor: SceneEditorState,
        rays: ViewportRays,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        if (editor.activeScene == null || editor.placement is ScenePlacement.Locating) return
        when (val tool = editor.activeTool) {
            is SceneTool.Place -> {
                val placementPos =
                    SceneRayPicker.computePlacementPosition(
                        rays = rays,
                        anchorKind = tool.assetId.defaultAnchorKind,
                        transform = editor.sceneToWorld,
                    )
                val placed =
                    PlacedObject(
                        id = PlacedObjectId.random(),
                        assetId = tool.assetId,
                        position = placementPos,
                        anchorKind = tool.assetId.defaultAnchorKind,
                    )
                dispatch(ArEngineAction.AddPlacedObject(placed, System.currentTimeMillis()))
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

@Composable
fun ScenesManagerDialog(
    scenes: List<ArScene>,
    activeScene: ArScene?,
    currentGeoOrigin: GeoOrigin?,
    onCreateScene: (name: String) -> Unit,
    onOpenScene: (ArScene) -> Unit,
    onRenameScene: (ArScene, String) -> Unit,
    onDuplicateScene: (ArScene) -> Unit,
    onDeleteScene: (ArScene) -> Unit,
    onCloseActiveScene: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nameInput by remember { mutableStateOf("Garden Test") }
    var renamingScene by remember { mutableStateOf<ArScene?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "AR Scenes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("New Scene Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onCreateScene(nameInput.trim().ifEmpty { "Garden Scene" }) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Create here", maxLines = 1)
                }
                Text(
                    text = "Saves this spot with GPS and the compass, so the scene reopens here.",
                    style = MaterialTheme.typography.bodySmall,
                )

                HorizontalDivider()

                if (scenes.isEmpty()) {
                    Text(
                        text = "No saved scenes yet. Create one above to place 3D objects.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(scenes, key = { it.id.value }) { scene ->
                            SceneListRow(
                                scene = scene,
                                isActive = scene.id == activeScene?.id,
                                currentGeoOrigin = currentGeoOrigin,
                                onOpen = { onOpenScene(scene) },
                                onRenameClick = {
                                    renamingScene = scene
                                    renameText = scene.name
                                },
                                onDuplicate = { onDuplicateScene(scene) },
                                onDelete = { onDeleteScene(scene) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            if (activeScene != null) {
                TextButton(onClick = onCloseActiveScene) { Text("Unload Scene") }
            }
        },
    )

    val targetToRename = renamingScene
    if (targetToRename != null) {
        AlertDialog(
            onDismissRequest = { renamingScene = null },
            title = { Text("Rename Scene") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Scene Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameScene(targetToRename, renameText)
                        renamingScene = null
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingScene = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SceneListRow(
    scene: ArScene,
    isActive: Boolean,
    currentGeoOrigin: GeoOrigin?,
    onOpen: () -> Unit,
    onRenameClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val anchor = scene.anchor
    val spotLabel =
        when {
            anchor == null -> "no spot"
            currentGeoOrigin == null -> "spot saved"
            else -> ScenePlacementText.distance(currentGeoOrigin.distanceTo(anchor.origin))
        }

    Surface(
        color = if (isActive) Color(0xFF1A3A46) else Color(0xFF12232C),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = scene.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${scene.objects.size} obj | $spotLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF90B8C4),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(if (isActive) "Active" else "Open")
                }
                TextButton(onClick = onRenameClick, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("Rename")
                }
                TextButton(onClick = onDuplicate, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("Copy")
                }
                TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun AssetPickerDialog(
    onSelectAsset: (AssetId) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedCategory by remember { mutableStateOf(AssetCategory.ANIMALS) }
    val categoryAssets = remember(selectedCategory) { AssetId.byCategory(selectedCategory) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add 3D Object (${AssetId.entries.size} Assets)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AssetCategory.entries.forEach { cat ->
                        val active = cat == selectedCategory
                        Button(
                            onClick = { selectedCategory = cat },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor =
                                        if (active) MaterialTheme.colorScheme.primary else Color(0xFF1D313B),
                                ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = cat.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                ) {
                    items(categoryAssets, key = { it.name }) { asset ->
                        OutlinedButton(
                            onClick = { onSelectAsset(asset) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = asset.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun SelectedObjectInspectorCard(
    placedObject: PlacedObject,
    onUpdateObject: (PlacedObject) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xD80B161C),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text =
                        String.format(
                            Locale.US,
                            "%s | (%.1f, %.1f, %.1f)m | %s",
                            placedObject.assetId.displayName,
                            placedObject.position.x,
                            placedObject.position.y,
                            placedObject.position.z,
                            placedObject.anchorKind.displayName,
                        ),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClearSelection, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("Done")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InspectorNudgeButton("X-", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dx = -0.5f)))
                }
                InspectorNudgeButton("X+", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dx = 0.5f)))
                }
                InspectorNudgeButton("Y-", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dy = -0.5f)))
                }
                InspectorNudgeButton("Y+", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dy = 0.5f)))
                }
                InspectorNudgeButton("Z-", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dz = -0.5f)))
                }
                InspectorNudgeButton("Z+", Modifier.weight(1f)) {
                    onUpdateObject(placedObject.copy(position = placedObject.position.translated(dz = 0.5f)))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = String.format(Locale.US, "Scale %.1fx", placedObject.scale.value),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFFB8CDD4),
                )
                Slider(
                    value = placedObject.scale.value.coerceIn(0.2f, 5.0f),
                    onValueChange = { s -> onUpdateObject(placedObject.copy(scale = PositiveScale.clamped(s))) },
                    valueRange = 0.2f..5.0f,
                    modifier = Modifier.weight(1f),
                )
                InspectorNudgeButton("Rot", Modifier) {
                    val nextYaw = (placedObject.yaw + Degrees(22.5f)).normalizedSigned()
                    onUpdateObject(placedObject.copy(yaw = nextYaw))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val toggled =
                            if (placedObject.anchorKind == AnchorKind.GROUND_6DOF) {
                                AnchorKind.SKY_DOME_3DOF
                            } else {
                                AnchorKind.GROUND_6DOF
                            }
                        onUpdateObject(placedObject.copy(anchorKind = toggled))
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1.2f),
                ) {
                    Text(text = placedObject.anchorKind.displayName, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDuplicate,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(0.9f),
                ) {
                    Text(text = "Copy", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF5350)),
                    modifier = Modifier.weight(0.9f),
                ) {
                    Text(text = "Delete", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun SceneEditorModalHost(
    dialogState: SceneDialogState,
    editorState: SceneEditorState,
    sceneRepository: SceneRepository,
    withPreciseLocation: (() -> Unit) -> Unit,
    onDismissScenes: () -> Unit,
    onDismissAssetPicker: () -> Unit,
    dispatch: (ArEngineAction) -> Unit,
) {
    if (dialogState.showScenesDialog) {
        ScenesManagerDialog(
            scenes = editorState.savedScenes,
            activeScene = editorState.activeScene,
            currentGeoOrigin = dialogState.currentGeoOrigin,
            onCreateScene = { name ->
                onDismissScenes()
                withPreciseLocation {
                    dispatch(ArEngineAction.SceneCreated(sceneRepository.create(name = name)))
                }
            },
            onOpenScene = { scene ->
                onDismissScenes()
                if (scene.anchor == null) {
                    dispatch(ArEngineAction.OpenScene(scene))
                } else {
                    withPreciseLocation { dispatch(ArEngineAction.OpenScene(scene)) }
                }
            },
            onRenameScene = { scene, newName ->
                sceneRepository.rename(scene.id, newName)
                dispatch(ArEngineAction.ScenesLoaded(sceneRepository.listAll()))
            },
            onDuplicateScene = { scene ->
                sceneRepository.duplicate(scene.id)
                dispatch(ArEngineAction.ScenesLoaded(sceneRepository.listAll()))
            },
            onDeleteScene = { scene ->
                sceneRepository.delete(scene.id)
                dispatch(ArEngineAction.ScenesLoaded(sceneRepository.listAll()))
            },
            onCloseActiveScene = {
                dispatch(ArEngineAction.CloseScene)
                onDismissScenes()
            },
            onDismiss = onDismissScenes,
        )
    }

    if (dialogState.showAssetPickerDialog) {
        AssetPickerDialog(
            onSelectAsset = { asset ->
                dispatch(ArEngineAction.SetSceneTool(SceneTool.Place(asset)))
                onDismissAssetPicker()
            },
            onDismiss = onDismissAssetPicker,
        )
    }
}

@Composable
private fun InspectorNudgeButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        modifier = modifier,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
