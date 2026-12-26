package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.CompassTrust
import com.dewijones.outdoorar.ar.geo.GeoFixture
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.ShownHereReason
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.SurveyPurpose
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.geo.WorldSurvey
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScenePlacementReducerTest {
    private val cube =
        PlacedObject(
            id = PlacedObjectId("cube"),
            assetId = AssetId.METER_CUBE,
            position = SceneOffsetMeters(0f, 0.3f, -4f),
        )
    private val unanchored = ArScene(id = SceneId("scene_1"), name = "Garden", objects = listOf(cube))
    private val anchored = unanchored.copy(origin = GeoFixture.HOME, sceneNorth = Degrees.ZERO)

    private var state = ArEngineState()
    private val log = mutableListOf<String>()

    @Test
    fun openingAnAnchoredSceneHidesItUntilItIsPlacedOnce() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))

        assertEquals(ScenePlacement.Locating, placement())
        assertTrue(state.sceneEditor.toRenderSnapshot().objects.isEmpty())
        assertEquals("Finding your position...", status())
        assertEquals(SurveyPurpose.FIND_SCENE, survey().purpose)
        assertEquals(TrackingWorld.GYRO, survey().world)

        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -5f), trueNorth = Degrees(90f)))

        assertTrue(placement() is ScenePlacement.Placed)
        assertNull(state.sceneEditor.survey)
        assertEquals(listOf(cube), state.sceneEditor.toRenderSnapshot().objects)
        assertVecEquals(Vec3(-9f, 0.3f, 0f), drawn(cube))
        assertEquals("Garden is at its saved spot, 5 m north. GPS is within 4 m.", status())
    }

    @Test
    fun anObjectChosenTooEarlySaysToWaitUntilThePositionIsFound() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        dispatch(ArEngineAction.SetSceneTool(SceneTool.Place(AssetId.CAT)))
        assertEquals("Wait until your position is found, then place the Cat.", state.bannerMessage)

        finish(GeoFixture.survey())

        assertEquals("Tap where you want the Cat", state.bannerMessage)
        assertEquals(SceneTool.Place(AssetId.CAT), state.sceneEditor.activeTool)
    }

    @Test
    fun theYawNudgeIsAllowedForWhenPlacing() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(
            GeoFixture.survey(phone = GeoFixture.fromHome(north = -5f), trueNorth = Degrees(90f)),
            yawNudge = Degrees(90f),
        )

        assertVecEquals(Vec3(0f, 0.3f, -9f), drawn(cube))
    }

    @Test
    fun aFailedMeasurementShowsTheSceneHereAndSaysWhy() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        fail(SurveyProblem.PermissionMissing)

        assertEquals(
            ScenePlacement.ShownHere(reason = ShownHereReason.SurveyFailed(SurveyProblem.PermissionMissing)),
            placement(),
        )
        assertVecEquals(cube.position.toVec3(), drawn(cube))
        assertEquals(
            "Garden is shown around you, not at its saved spot: precise location is not allowed for this app.",
            status(),
        )
    }

    @Test
    fun aSceneMoreThanAHundredMetresAwayIsShownHereWithItsDistanceAndDirection() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(east = -3_677f, north = -3_677f)))

        assertVecEquals(cube.position.toVec3(), drawn(cube))
        assertEquals("Garden is 5.2 km north-east, so it is shown here instead.", status())
        assertEquals(anchored, state.sceneEditor.activeScene)

        dispatch(ArEngineAction.LocateScene)
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -99f)))
        assertTrue(placement() is ScenePlacement.Placed)

        dispatch(ArEngineAction.LocateScene)
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -101f)))
        assertEquals("Garden is 101 m north, so it is shown here instead.", status())
    }

    @Test
    fun creatingASceneNeverMovesItsObjectsAndSavesTheSpotWhenMeasured() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.SceneCreated(unanchored.copy(objects = emptyList())))
        assertEquals(SurveyPurpose.SAVE_NEW_SCENE, survey().purpose)
        assertEquals("Saving this spot... You can add objects while you wait.", status())

        dispatch(ArEngineAction.AddPlacedObject(cube, NOW))
        val before = drawn(cube)
        assertEquals(listOf(cube), state.sceneEditor.toRenderSnapshot().objects)

        finish(GeoFixture.survey(trueNorth = Degrees(35f)), yawNudge = Degrees(10f))

        assertVecEquals(before, drawn(cube))
        assertEquals(cube.id, state.sceneEditor.selectedObjectId)
        val saved = requireNotNull(state.sceneEditor.activeScene)
        assertEquals(25f, requireNotNull(saved.anchor).sceneNorth.value, 1e-3f)
        assertEquals(NOW, saved.updatedAtEpochMs)
        assertEquals(listOf(saved), state.sceneEditor.savedScenes)
        assertEquals("Spot saved. GPS is within 4 m.", status())
    }

    @Test
    fun aNewSceneStaysUnanchoredWhenItsMeasurementFails() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.SceneCreated(unanchored))
        fail(SurveyProblem.CompassUnreliable)

        assertNull(state.sceneEditor.activeScene?.anchor)
        assertVecEquals(cube.position.toVec3(), drawn(cube))
        assertEquals(
            "Spot not saved: the compass needs calibrating. Move the phone in a figure of eight, then try again.",
            status(),
        )
    }

    @Test
    fun resultsFromAnOlderFrameOrAnotherSceneAreDiscarded() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        val firstId = survey().id
        dispatch(ArEngineAction.OpenScene(anchored.copy(id = SceneId("scene_2"))))
        val waiting = state

        finish(GeoFixture.survey(), surveyId = firstId)
        assertEquals(waiting, state)
        assertTrue(log.last().startsWith("dewidebug geo: measurement $firstId discarded as stale"))

        dispatch(ArEngineAction.CloseScene)
        val closed = state
        finish(GeoFixture.survey(), surveyId = waiting.sceneEditor.surveysStarted)
        assertEquals(closed, state)
    }

    @Test
    fun everyChangeOfTrackingFrameMeasuresAgain() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())

        dispatch(ArEngineAction.LifecyclePaused)
        assertEquals(ScenePlacement.Locating, placement())
        assertFalse(survey().world.canBeSurveyed)

        dispatch(ArEngineAction.LifecycleResumed)
        assertEquals(TrackingWorld.GYRO, survey().world)
        finish(GeoFixture.survey())
        assertTrue(placement() is ScenePlacement.Placed)

        dispatch(ArEngineAction.SelectArCoreLive)
        assertEquals(ScenePlacement.Locating, placement())
        dispatch(ArEngineAction.ArCoreSessionResumed)
        assertEquals(ScenePlacement.Locating, placement())
        assertEquals(TrackingWorld.ARCORE, survey().world)
    }

    @Test
    fun actionsThatKeepTheFrameKeepThePlacement() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())
        val placed = placement()

        dispatch(
            ArEngineAction.ToggleControlDeck,
            ArEngineAction.SelectPure3DoF,
            ArEngineAction.ScenesLoaded(listOf(anchored)),
            ArEngineAction.NudgeCalibrationHeading(Degrees.ZERO, NOW),
        )

        assertEquals(placed, placement())
        assertNull(state.sceneEditor.survey)
    }

    @Test
    fun movingOrRotatingAPlacedSceneMarksItAdjustedUntilSavedOrRelocated() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())
        assertTrue(placement() is ScenePlacement.Placed)

        dispatch(ArEngineAction.MoveScene(SceneMoveDirection.RIGHT, cameraFacing = Degrees.ZERO))

        assertTrue(placement() is ScenePlacement.Adjusted)
        assertNull(state.sceneEditor.survey)
        assertEquals(
            "Garden adjusted from its saved spot. Tap Save this spot to keep it here.",
            status(),
        )
        assertTrue(log.last().contains("scene adjusted manually"))
        assertFalse(log.last().contains("Garden"))

        dispatch(ArEngineAction.SaveSceneSpot)
        finish(GeoFixture.survey())
        assertTrue(placement() is ScenePlacement.Placed)
        assertEquals("Spot saved. GPS is within 4 m.", status())

        dispatch(ArEngineAction.NudgeCalibrationHeading(Degrees(15f), NOW))
        assertTrue(placement() is ScenePlacement.Adjusted)
        assertNull(state.sceneEditor.survey)
        assertEquals(
            "Garden adjusted from its saved spot. Tap Save this spot to keep it here.",
            status(),
        )

        dispatch(ArEngineAction.LocateScene)
        finish(GeoFixture.survey())
        assertTrue(placement() is ScenePlacement.Placed)
        assertTrue(status().startsWith("Garden is at its saved spot"))
    }

    @Test
    fun movingUnanchoredOrShownHereSceneKeepsItsPlacementKind() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(unanchored))
        dispatch(
            ArEngineAction.MoveScene(SceneMoveDirection.FURTHER, cameraFacing = Degrees.ZERO),
            ArEngineAction.NudgeCalibrationHeading(Degrees(10f), NOW),
        )
        assertTrue(placement() is ScenePlacement.NotAnchored)
        assertEquals("No saved spot. Tap Align, then Save this spot.", status())

        dispatch(ArEngineAction.OpenScene(anchored))
        fail(SurveyProblem.PermissionMissing)
        dispatch(
            ArEngineAction.MoveScene(SceneMoveDirection.LEFT, cameraFacing = Degrees.ZERO),
            ArEngineAction.NudgeCalibrationHeading(Degrees(-10f), NOW),
        )
        assertTrue(placement() is ScenePlacement.ShownHere)
        assertTrue(status().startsWith("Garden is shown around you, not at its saved spot"))
    }

    @Test
    fun replayNeverMeasures() {
        dispatch(
            ArEngineAction.LifecycleResumed,
            ArEngineAction.OpenScene(anchored),
            ArEngineAction.StartReplayRequested("content://docs/walk.mp4"),
        )
        assertNull(state.sceneEditor.survey)
        assertEquals(
            ScenePlacement.ShownHere(reason = ShownHereReason.SurveyFailed(SurveyProblem.Replaying)),
            placement(),
        )

        dispatch(
            ArEngineAction.ReplayStarted("walk.mp4"),
            ArEngineAction.LocateScene,
            ArEngineAction.SaveSceneSpot,
        )
        assertNull(state.sceneEditor.survey)

        dispatch(ArEngineAction.SceneCreated(unanchored.copy(id = SceneId("scene_2"))))
        assertNull(state.sceneEditor.survey)
        assertEquals(ScenePlacement.NotAnchored(problem = SurveyProblem.Replaying), placement())
    }

    @Test
    fun aFrameChangeWhileANewSceneIsMeasuredRestartsOnlyWhileItIsEmpty() {
        dispatch(
            ArEngineAction.SceneCreated(unanchored.copy(objects = emptyList())),
            ArEngineAction.LifecycleResumed,
        )
        assertEquals(SurveyPurpose.SAVE_NEW_SCENE, survey().purpose)
        assertEquals(TrackingWorld.GYRO, survey().world)

        dispatch(ArEngineAction.AddPlacedObject(cube, NOW), ArEngineAction.SelectArCoreLive)
        assertNull(state.sceneEditor.survey)
        assertEquals(ScenePlacement.NotAnchored(problem = SurveyProblem.ViewReset), placement())
        assertEquals("Spot not saved: the view was reset first. Tap Align, then Save this spot.", status())

        dispatch(ArEngineAction.ArCoreSessionResumed)
        assertEquals(ScenePlacement.NotAnchored(problem = SurveyProblem.ViewReset), placement())
    }

    @Test
    fun movingTheSceneIsRuntimeOnlyAndSavingTheSpotKeepsIt() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())
        dispatch(ArEngineAction.MoveScene(SceneMoveDirection.FURTHER, cameraFacing = Degrees.ZERO))

        assertVecEquals(Vec3(0f, 0.3f, -4.5f), drawn(cube))
        assertEquals(anchored, state.sceneEditor.activeScene)

        dispatch(ArEngineAction.SaveSceneSpot)
        assertEquals("Saving this spot...", status())
        assertEquals(listOf(cube), state.sceneEditor.toRenderSnapshot().objects)
        finish(GeoFixture.survey())

        assertVecEquals(Vec3(0f, 0.3f, -4.5f), drawn(cube))
        val origin = requireNotNull(state.sceneEditor.activeScene?.origin)
        assertEquals(0.5f, GeoFixture.HOME.offsetTo(origin).north.value, 0.02f)
    }

    @Test
    fun anOldSceneBecomesAnchoredBySavingTheSpot() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(unanchored))
        assertNull(state.sceneEditor.survey)
        assertEquals("No saved spot. Tap Align, then Save this spot.", status())

        dispatch(ArEngineAction.LocateScene)
        assertNull(state.sceneEditor.survey)

        dispatch(ArEngineAction.SaveSceneSpot)
        finish(GeoFixture.survey())
        assertNotNull(state.sceneEditor.activeScene?.anchor)
        assertEquals(0L, unanchored.updatedAtEpochMs)
        assertEquals(NOW, state.sceneEditor.activeScene?.updatedAtEpochMs)
        assertVecEquals(cube.position.toVec3(), drawn(cube))
    }

    @Test
    fun savingIsRefusedWithAReasonWhenAPermissionDialogResetTheView() {
        dispatch(
            ArEngineAction.LifecycleResumed,
            ArEngineAction.OpenScene(unanchored),
            ArEngineAction.LifecyclePaused,
            ArEngineAction.SaveSceneSpot,
            ArEngineAction.LifecycleResumed,
        )

        assertNull(state.sceneEditor.survey)
        assertEquals(unanchored, state.sceneEditor.activeScene)
        assertEquals(
            "Spot not saved: the view was reset first. Tap Align, then Save this spot.",
            state.bannerMessage,
        )
    }

    @Test
    fun aFailedOrInterruptedSaveKeepsTheOldSpotAndSaysSo() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())
        val placed = placement()

        dispatch(ArEngineAction.SaveSceneSpot)
        fail(SurveyProblem.NoFix)
        assertEquals(placed, placement())
        assertEquals(anchored, state.sceneEditor.activeScene)
        assertEquals(
            "Spot not saved: no GPS position arrived. Try again with a clear view of the sky.",
            state.bannerMessage,
        )

        dispatch(ArEngineAction.SaveSceneSpot, ArEngineAction.LifecyclePaused)
        assertEquals(ScenePlacement.Locating, placement())
        assertEquals(
            "Spot not saved: the view was reset first. Tap Align, then Save this spot.",
            state.bannerMessage,
        )
    }

    @Test
    fun switchingAnObjectBetweenGroundAndSkyLeavesItWhereItIsDrawn() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -20f), trueNorth = Degrees(50f)))
        val before = drawn(cube)

        dispatch(ArEngineAction.UpdatePlacedObject(cube.copy(anchorKind = AnchorKind.SKY_DOME_3DOF), NOW))

        assertVecEquals(before, drawn(requireNotNull(state.sceneEditor.activeScene).objects.single()))
    }

    @Test
    fun aLowAccuracyCompassIsMentioned() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey(compassTrust = CompassTrust.LOW))

        assertTrue(status().startsWith("Garden is at its saved spot, right where you are. GPS is within 4 m."))
        assertTrue(status().contains("figure of eight"))
    }

    @Test
    fun aReadingTakenAtTheCutOffIsLoggedAsOne() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey().copy(isNorthSettled = false, isPositionConfirmed = false))

        val ended = log.single { it.contains("ended") }
        assertTrue(ended.contains("north_reading=cut_off"), ended)
        assertTrue(ended.contains("gps_confirmed=false"), ended)
    }

    @Test
    fun decisionsAreLoggedOnceWithoutCoordinatesOrSceneNames() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -5f), trueNorth = Degrees(90f)))
        dispatch(ArEngineAction.ToggleControlDeck, ArEngineAction.SelectObject(cube.id))

        assertEquals(
            listOf(
                "dewidebug geo: tracking world NONE -> GYRO",
                "dewidebug geo: measurement 1 started purpose=FIND_SCENE world=GYRO",
                "dewidebug geo: scene hidden until placed",
                "dewidebug geo: measurement 1 ended result=ok gps_accuracy_m=4.0 gps_confirmed=true " +
                    "world_true_north_deg=90.0 north_spread_deg=1.00 north_reading=settled compass=GOOD " +
                    "yaw_nudge_deg=0.0",
                "dewidebug geo: scene placed by=FIND_SCENE heading_deg=-90.0 shift_x_m=-5.00",
            ),
            log.map { it.substringBefore(" shift_z_m") },
        )

        dispatch(ArEngineAction.LocateScene)
        finish(GeoFixture.survey(phone = GeoFixture.fromHome(north = -5_000f)))
        dispatch(ArEngineAction.SaveSceneSpot, ArEngineAction.LifecyclePaused)

        for (line in log) {
            assertFalse(line.contains("Garden"), line)
            assertFalse(Regex("latitude|longitude|51\\.\\d|52\\.0|-4\\.0\\d", RegexOption.IGNORE_CASE) in line, line)
        }
    }

    @Test
    fun aSceneWithoutASpotStaysWhereItIsWhenWalkingStartsAndStops() {
        dispatch(
            ArEngineAction.LifecycleResumed,
            ArEngineAction.OpenScene(unanchored),
            ArEngineAction.MoveScene(SceneMoveDirection.RIGHT, cameraFacing = Degrees.ZERO),
        )
        assertVecEquals(Vec3(0.5f, 0.3f, -4f), drawn(cube))

        val banner = state.bannerMessage
        dispatch(ArEngineAction.WalkAroundStarted)
        assertEquals(TrackingWorld.ARCORE, state.trackingWorld)
        assertEquals(banner, state.bannerMessage)
        assertVecEquals(Vec3(0.5f, 0.3f, -4f), drawn(cube))

        dispatch(ArEngineAction.WalkAroundEnded(stoodAt = Vec3(1f, 0.2f, -3f)))
        assertEquals(TrackingWorld.GYRO, state.trackingWorld)
        assertVecEquals(Vec3(-0.5f, 0.3f, -1f), drawn(cube))
        assertEquals(unanchored, state.sceneEditor.activeScene)
        assertNull(state.sceneEditor.survey)
    }

    @Test
    fun hidingTheAppWhileLookingAroundKeepsAMovedSceneButLeavingArCoreDoesNot() {
        dispatch(
            ArEngineAction.LifecycleResumed,
            ArEngineAction.OpenScene(unanchored),
            ArEngineAction.MoveScene(SceneMoveDirection.RIGHT, cameraFacing = Degrees.ZERO),
            ArEngineAction.LifecyclePaused,
            ArEngineAction.LifecycleResumed,
        )
        assertVecEquals(Vec3(0.5f, 0.3f, -4f), drawn(cube))

        dispatch(ArEngineAction.SelectArCoreLive, ArEngineAction.ArCoreSessionResumed)
        dispatch(ArEngineAction.MoveScene(SceneMoveDirection.RIGHT, cameraFacing = Degrees.ZERO))
        assertVecEquals(Vec3(0.5f, 0.3f, -4f), drawn(cube))
        dispatch(ArEngineAction.LifecyclePaused, ArEngineAction.LifecycleResumed)
        assertVecEquals(Vec3(0f, 0.3f, -4f), drawn(cube))
    }

    @Test
    fun aSceneWithASpotIsMeasuredAgainForWalkingAndForLookingAround() {
        dispatch(ArEngineAction.LifecycleResumed, ArEngineAction.OpenScene(anchored))
        finish(GeoFixture.survey())

        dispatch(ArEngineAction.WalkAroundStarted)
        assertEquals(ScenePlacement.Locating, placement())
        assertEquals(TrackingWorld.ARCORE, survey().world)
        finish(GeoFixture.survey())
        assertTrue(placement() is ScenePlacement.Placed)

        dispatch(ArEngineAction.WalkAroundEnded(stoodAt = Vec3(0f, 0f, -3f)))
        assertEquals(ScenePlacement.Locating, placement())
        assertEquals(TrackingWorld.GYRO, survey().world)
    }

    private fun dispatch(vararg actions: ArEngineAction) {
        for (action in actions) {
            val before = state
            state = ArEngineReducer.reduce(before, action)
            log += ScenePlacementLog.linesFor(before, action, state)
        }
    }

    private fun finish(
        measured: WorldSurvey,
        yawNudge: Degrees = Degrees.ZERO,
        surveyId: Int = survey().id,
    ) {
        dispatch(ArEngineAction.SurveyFinished(surveyId, SurveyOutcome.Measured(measured), yawNudge, NOW))
    }

    private fun fail(problem: SurveyProblem) {
        dispatch(ArEngineAction.SurveyFinished(survey().id, SurveyOutcome.Failed(problem), Degrees.ZERO, NOW))
    }

    private fun survey(): SurveyRequest = requireNotNull(state.sceneEditor.survey)

    private fun placement(): ScenePlacement = state.sceneEditor.placement

    private fun status(): String = requireNotNull(ScenePlacementText.statusFor(state.sceneEditor))

    private fun drawn(placedObject: PlacedObject): Vec3 =
        state.sceneEditor.sceneToWorld.toWorld(placedObject.position, placedObject.anchorKind)

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(0f, expected.distanceTo(actual), 0.02f, "Expected $expected but was $actual")
    }

    private companion object {
        const val NOW = 1_000L
    }
}
