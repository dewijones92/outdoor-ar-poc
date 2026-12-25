package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import kotlin.test.Test
import kotlin.test.assertEquals

class SceneEditTest {
    private val scene = ArScene.create(name = "Fort", nowEpochMs = 1_000L)
    private val cube = PlacedObject(id = PlacedObjectId.random(), assetId = AssetId.METER_CUBE)
    private val empty = SceneEditorState(activeScene = scene)
    private val withCube = SceneEditorState(activeScene = scene.copy(objects = listOf(cube)))
    private val cubeSelected = withCube.copy(selectedObjectId = cube.id)

    @Test
    fun eachKindOfEditIsNamed() {
        assertEquals(SceneEdit.PLACED, SceneEdit.between(empty, cubeSelected))
        assertEquals(SceneEdit.SELECTED, SceneEdit.between(withCube, cubeSelected))
        assertEquals(SceneEdit.DELETED, SceneEdit.between(cubeSelected, empty))
    }

    @Test
    fun nothingNewIsNoEdit() {
        assertEquals(SceneEdit.NONE, SceneEdit.between(cubeSelected, cubeSelected))
        assertEquals(SceneEdit.NONE, SceneEdit.between(cubeSelected, withCube))
    }

    @Test
    fun openingAnotherSceneIsNotAnEdit() {
        val other = SceneEditorState(activeScene = ArScene.create(name = "Field", nowEpochMs = 1_000L))

        assertEquals(SceneEdit.NONE, SceneEdit.between(other, withCube))
        assertEquals(SceneEdit.NONE, SceneEdit.between(withCube, SceneEditorState()))
    }
}
