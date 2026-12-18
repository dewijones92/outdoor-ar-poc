package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.TestViewport
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.PositiveScale
import com.dewijones.outdoorar.ar.scene.SceneId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SceneViewportInteractionsTest {
    private val viewport = TestViewport(position = Vec3(0f, 1.5f, 0f))
    private val cube =
        PlacedObject(
            id = PlacedObjectId("cube"),
            assetId = AssetId.METER_CUBE,
            position = SceneOffsetMeters(0f, 0.3f, -4f),
        )
    private val scene =
        ArScene(
            id = SceneId("scene_1"),
            name = "Garden Test",
            objects = listOf(cube),
        )

    private var state = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.OpenScene(scene))
    private val dispatch: (ArEngineAction) -> Unit = { action -> state = ArEngineReducer.reduce(state, action) }

    @Test
    fun tappingAnObjectSelectsItAndTappingEmptySkyClearsTheSelection() {
        SceneViewportInteractions.handleViewportTap(state.sceneEditor, viewport.raysAt(540f, 1400f), NOW, dispatch)
        assertEquals(cube.id, state.sceneEditor.selectedObjectId)

        SceneViewportInteractions.handleViewportTap(state.sceneEditor, viewport.raysAt(540f, 200f), NOW, dispatch)
        assertNull(state.sceneEditor.selectedObjectId)
    }

    @Test
    fun objectsCanOnlyBeGrabbedWithTheInspectTool() {
        val rays = viewport.raysAt(540f, 1400f)
        assertNotNull(SceneViewportInteractions.grabObject(state.sceneEditor, rays))

        dispatch(ArEngineAction.SetSceneTool(SceneTool.AlignOrigin))
        assertNull(SceneViewportInteractions.grabObject(state.sceneEditor, rays))

        dispatch(ArEngineAction.SetSceneTool(SceneTool.Place(AssetId.CAT)))
        assertNull(SceneViewportInteractions.grabObject(state.sceneEditor, rays))
    }

    @Test
    fun draggingMovesTheCurrentObjectWithoutRevertingOtherEdits() {
        val drag =
            requireNotNull(SceneViewportInteractions.grabObject(state.sceneEditor, viewport.raysAt(540f, 1700f)))
        dispatch(ArEngineAction.UpdatePlacedObject(cube.copy(scale = PositiveScale.clamped(2f)), 1_000L))

        SceneViewportInteractions.handleObjectDrag(
            state.sceneEditor,
            drag,
            viewport.raysAt(300f, 1700f),
            NOW,
            dispatch,
        )

        val moved = requireNotNull(state.sceneEditor.activeScene).objects.single()
        assertEquals(PositiveScale.clamped(2f), moved.scale)
        assertNotEquals(cube.position, moved.position)
        assertEquals(cube.position.y, moved.position.y, 0f)
        assertEquals(NOW, state.sceneEditor.activeScene?.updatedAtEpochMs)
    }

    @Test
    fun nothingCanBeTappedGrabbedOrPlacedWhileTheSceneIsBeingLocated() {
        val anchored =
            scene.copy(
                origin = GeoOrigin(Latitude.clamped(52.0), Longitude.clamped(-4.0)),
                sceneNorth = Degrees.ZERO,
            )
        dispatch(ArEngineAction.LifecycleResumed)
        dispatch(ArEngineAction.OpenScene(anchored))
        assertEquals(ScenePlacement.Locating, state.sceneEditor.placement)

        val rays = viewport.raysAt(540f, 1400f)
        assertNull(SceneViewportInteractions.grabObject(state.sceneEditor, rays))

        dispatch(ArEngineAction.SetSceneTool(SceneTool.Place(AssetId.CAT)))
        SceneViewportInteractions.handleViewportTap(state.sceneEditor, rays, NOW, dispatch)
        assertEquals(listOf(cube), state.sceneEditor.activeScene?.objects)
    }

    @Test
    fun movingTheSceneFollowsTheWayTheCameraFaces() {
        val facingEast =
            ViewportCamera(
                projection = ViewportFixture.projection(),
                worldView = ViewportFixture.view(ViewportFixture.orientation(yaw = Degrees(90f))),
                skyView = ViewportFixture.view(ViewportFixture.orientation(yaw = Degrees(90f))),
            )

        SceneViewportInteractions.moveScene(SceneMoveDirection.FURTHER, facingEast, dispatch)
        assertEquals(0.5f, state.sceneEditor.placement.transform.shiftX.value, 1e-4f)
        assertEquals(0f, state.sceneEditor.placement.transform.shiftZ.value, 1e-4f)

        SceneViewportInteractions.moveScene(SceneMoveDirection.LEFT, facingEast, dispatch)
        assertEquals(0.5f, state.sceneEditor.placement.transform.shiftX.value, 1e-4f)
        assertEquals(-0.5f, state.sceneEditor.placement.transform.shiftZ.value, 1e-4f)
        assertEquals(listOf(cube), state.sceneEditor.activeScene?.objects)
    }

    @Test
    fun horizontalDragNudgesTheViewExceptWhenAligningTheScene() {
        val nudges = mutableListOf<Degrees>()
        val record: (Degrees) -> Unit = { nudges += it }
        SceneViewportInteractions.handleHorizontalDrag(10f, 0.5f, SceneTool.Inspect, NOW, record, dispatch)
        assertEquals(listOf(Degrees(5f)), nudges)
        assertEquals(Degrees.ZERO, state.sceneEditor.activeScene?.calibrationHeading)

        SceneViewportInteractions.handleHorizontalDrag(10f, 0.5f, SceneTool.AlignOrigin, NOW, record, dispatch)
        assertEquals(listOf(Degrees(5f)), nudges, "Aligning the scene must not nudge the view")
        assertEquals(Degrees(5f), state.sceneEditor.activeScene?.calibrationHeading)
        assertEquals(NOW, state.sceneEditor.activeScene?.updatedAtEpochMs)
    }

    private companion object {
        const val NOW = 2_000L
    }
}
