package com.dewijones.outdoorar.ui

import com.dewijones.outdoorar.ar.geo.GeoFixture
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyPurpose
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ControlDeckMode
import com.dewijones.outdoorar.ar.state.SceneTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutdoorArViewModelTest {
    private val cube =
        PlacedObject(
            id = PlacedObjectId("cube"),
            assetId = AssetId.METER_CUBE,
            position = SceneOffsetMeters(0f, 0.3f, -4f),
        )
    private val cat =
        PlacedObject(
            id = PlacedObjectId("cat"),
            assetId = AssetId.CAT,
            position = SceneOffsetMeters(1f, 0f, -3f),
        )
    private val unanchored =
        ArScene(
            id = SceneId("scene_1"),
            name = "Garden",
            objects = listOf(cube),
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
    private val anchored = unanchored.copy(origin = GeoFixture.HOME, sceneNorth = Degrees.ZERO)

    @Test
    fun viewModelPreservesOpenUnanchoredSceneAndEditorStateAcrossRotationLifecycle() {
        val viewModel = OutdoorArViewModel()
        viewModel.dispatch(ArEngineAction.LifecycleResumed)
        viewModel.dispatch(ArEngineAction.OpenScene(unanchored))
        viewModel.dispatch(ArEngineAction.AddPlacedObject(cat, updatedAtEpochMs = 2_000L))
        viewModel.dispatch(ArEngineAction.SelectObject(cat.id))
        viewModel.dispatch(ArEngineAction.SetSceneTool(SceneTool.AlignOrigin))
        viewModel.dispatch(ArEngineAction.SetOpacity(Opacity.clamped(0.45f)))
        viewModel.updateYawNudge(Degrees(18f))
        viewModel.setCustomTextureUri("content://docs/custom.png")

        viewModel.dispatch(ArEngineAction.LifecyclePaused)
        viewModel.dispatch(ArEngineAction.LifecycleResumed)
        viewModel.dispatch(ArEngineAction.ScenesLoaded(listOf(unanchored)))

        val state = viewModel.engineState.value
        assertEquals(unanchored.id, state.sceneEditor.activeScene?.id)
        assertEquals(listOf(cube, cat), state.sceneEditor.activeScene?.objects)
        assertEquals(cat.id, state.sceneEditor.selectedObjectId)
        assertEquals(SceneTool.AlignOrigin, state.sceneEditor.activeTool)
        assertEquals(ControlDeckMode.COMPACT, state.controlDeck)
        assertEquals(0.45f, state.opacity.value, 1e-4f)
        assertEquals(18f, viewModel.yawNudge.value, 1e-4f)
        assertEquals("content://docs/custom.png", viewModel.customTextureUriString)
    }

    @Test
    fun viewModelPreservesOpenAnchoredSceneAndRelocatesAfterRotationLifecycle() {
        val viewModel = OutdoorArViewModel()
        viewModel.dispatch(ArEngineAction.LifecycleResumed)
        viewModel.dispatch(ArEngineAction.OpenScene(anchored))
        val initialSurvey = requireNotNull(viewModel.engineState.value.sceneEditor.survey)
        viewModel.dispatch(
            ArEngineAction.SurveyFinished(
                surveyId = initialSurvey.id,
                outcome = SurveyOutcome.Measured(GeoFixture.survey()),
                yawNudge = Degrees.ZERO,
                updatedAtEpochMs = 3_000L,
            ),
        )
        viewModel.dispatch(ArEngineAction.SelectObject(cube.id))
        viewModel.dispatch(ArEngineAction.SetSceneTool(SceneTool.AlignOrigin))

        viewModel.dispatch(ArEngineAction.LifecyclePaused)
        viewModel.dispatch(ArEngineAction.LifecycleResumed)
        viewModel.dispatch(ArEngineAction.ScenesLoaded(listOf(anchored)))

        val relocating = viewModel.engineState.value
        assertEquals(anchored.id, relocating.sceneEditor.activeScene?.id)
        assertEquals(ControlDeckMode.COMPACT, relocating.controlDeck)
        assertNull(relocating.sceneEditor.selectedObjectId)
        assertEquals(SceneTool.Inspect, relocating.sceneEditor.activeTool)
        assertNull(relocating.bannerMessage)
        assertEquals(ScenePlacement.Locating, relocating.sceneEditor.placement)
        val resumedSurvey = requireNotNull(relocating.sceneEditor.survey)
        assertEquals(SurveyPurpose.FIND_SCENE, resumedSurvey.purpose)
        assertEquals(TrackingWorld.GYRO, resumedSurvey.world)

        viewModel.dispatch(
            ArEngineAction.SurveyFinished(
                surveyId = resumedSurvey.id,
                outcome = SurveyOutcome.Measured(GeoFixture.survey()),
                yawNudge = Degrees.ZERO,
                updatedAtEpochMs = 4_000L,
            ),
        )
        assertTrue(viewModel.engineState.value.sceneEditor.placement is ScenePlacement.Placed)
        assertEquals(listOf(cube), viewModel.engineState.value.sceneEditor.toRenderSnapshot().objects)
    }

    @Test
    fun viewModelClearsActiveSceneWhenDeletedFromDisk() {
        val viewModel = OutdoorArViewModel()
        viewModel.dispatch(ArEngineAction.LifecycleResumed)
        viewModel.dispatch(ArEngineAction.OpenScene(unanchored))

        viewModel.dispatch(ArEngineAction.ScenesLoaded(emptyList()))

        assertNull(viewModel.engineState.value.sceneEditor.activeScene)
    }
}
