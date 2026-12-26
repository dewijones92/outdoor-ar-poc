package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.TestViewport
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SceneRayPickerTest {
    @Test
    fun picksNearestObjectAlongCameraRayAndReturnsNullOnMiss() {
        val nearCrate =
            PlacedObject(
                id = PlacedObjectId("near"),
                assetId = AssetId.WOODEN_CRATE,
                position = SceneOffsetMeters(0f, 0f, -3f),
            )
        val farTower =
            PlacedObject(
                id = PlacedObjectId("far"),
                assetId = AssetId.WATCHTOWER,
                position = SceneOffsetMeters(0f, 0f, -9f),
            )
        val forwardRays = sharedRay(Vec3(0f, 0.4f, 0f), UnitVec3.FORWARD_NEG_Z)
        val hit = SceneRayPicker.pickObject(forwardRays, listOf(farTower, nearCrate))
        assertEquals(PlacedObjectId("near"), hit)

        val sideRays = sharedRay(Vec3(0f, 0.4f, 0f), UnitVec3.UNIT_X)
        assertNull(SceneRayPicker.pickObject(sideRays, listOf(farTower, nearCrate)))
    }

    @Test
    fun respectsSceneCalibrationHeadingDuringRayPick() {
        val objectNorth =
            PlacedObject(
                id = PlacedObjectId("north"),
                assetId = AssetId.METER_CUBE,
                position = SceneOffsetMeters(0f, 0f, -4f),
            )
        // Rotating scene heading +90 deg maps local -Z (0, 0, -4) onto world +X (4, 0, 0).
        val eastRays = sharedRay(Vec3(0f, 0.5f, 0f), UnitVec3.UNIT_X)
        val hit =
            SceneRayPicker.pickObject(
                rays = eastRays,
                objects = listOf(objectNorth),
                transform = SceneTransform(heading = Degrees(90f)),
            )
        assertEquals(PlacedObjectId("north"), hit)
    }

    @Test
    fun picksAShiftedObjectWhereItIsDrawnAndNotWhereItIsSaved() {
        val cube =
            PlacedObject(
                id = PlacedObjectId("cube"),
                assetId = AssetId.METER_CUBE,
                position = SceneOffsetMeters(0f, 0f, -4f),
            )
        val transform = SceneTransform(heading = Degrees(90f), shiftX = Meters(2f), shiftZ = Meters(-10f))

        val drawnRays = sharedRay(Vec3(6f, 0.5f, 0f), UnitVec3.FORWARD_NEG_Z)
        assertEquals(cube.id, SceneRayPicker.pickObject(drawnRays, listOf(cube), transform))

        val savedRays = sharedRay(Vec3(0f, 0.5f, 0f), UnitVec3.FORWARD_NEG_Z)
        assertNull(SceneRayPicker.pickObject(savedRays, listOf(cube), transform))
    }

    @Test
    fun levelCentreTouchPlacesGroundAtDefaultDistanceAndSkyOnCameraCentredDome() {
        val rays = TestViewport(position = Vec3(0f, 1.5f, 0f)).raysAt(540f, 1200f)

        val groundPos = SceneRayPicker.computePlacementPosition(rays, AnchorKind.GROUND_6DOF)
        assertEquals(0f, groundPos.x, 1e-3f)
        assertEquals(0.3f, groundPos.y, 1e-3f)
        assertEquals(-3.5f, groundPos.z, 1e-3f)

        val skyPos = SceneRayPicker.computePlacementPosition(rays, AnchorKind.SKY_DOME_3DOF)
        assertEquals(0f, skyPos.x, 1e-3f)
        assertEquals(0f, skyPos.y, 1e-3f)
        assertEquals(-12.0f, skyPos.z, 1e-3f)
    }

    @Test
    fun groundPlacementLandsUnderTheTouchedPixel() {
        val viewport =
            TestViewport(
                position = Vec3(2f, 1.4f, -1f),
                orientation = ViewportFixture.orientation(yaw = Degrees(40f), pitch = Degrees(-20f)),
                projection = ViewportFixture.projection(offCentreX = 0.08f, offCentreY = -0.05f),
            )
        val transform = SceneTransform(heading = Degrees(30f), shiftX = Meters(4f), shiftZ = Meters(-7f))

        for ((xPx, yPx) in listOf(250f to 1300f, 540f to 1300f, 900f to 1700f)) {
            val placed =
                SceneRayPicker.computePlacementPosition(
                    rays = viewport.raysAt(xPx, yPx),
                    anchorKind = AnchorKind.GROUND_6DOF,
                    transform = transform,
                )
            val reprojected = viewport.projectWorld(transform.toWorld(placed, AnchorKind.GROUND_6DOF))
            assertEquals(xPx, reprojected.xPx, 1f)
            assertEquals(yPx, reprojected.yPx, 1f)
            assertEquals(0.2f, placed.y, 1e-3f)
        }
    }

    @Test
    fun touchingLeftPlacesLeftOfTouchingCentre() {
        val viewport = TestViewport(position = Vec3(0f, 1.5f, 0f))
        val left = SceneRayPicker.computePlacementPosition(viewport.raysAt(250f, 1700f), AnchorKind.GROUND_6DOF)
        val centre = SceneRayPicker.computePlacementPosition(viewport.raysAt(540f, 1700f), AnchorKind.GROUND_6DOF)

        assertEquals(0f, centre.x, 1e-3f)
        assertTrue(left.x < -0.5f, "Expected a clear shift left but was ${left.x}")
    }

    @Test
    fun groundPlacementDistanceIsBoundedAboveBelowAndNearTheHorizon() {
        val level = TestViewport(position = Vec3(0f, 1.5f, 0f))
        val aboveHorizon = SceneRayPicker.computePlacementPosition(level.raysAt(540f, 600f), AnchorKind.GROUND_6DOF)
        assertEquals(-3.5f, aboveHorizon.z, 1e-3f)
        assertEquals(0.3f, aboveHorizon.y, 1e-3f)

        val justBelowHorizon =
            SceneRayPicker.computePlacementPosition(level.raysAt(540f, 1210f), AnchorKind.GROUND_6DOF)
        assertEquals(-15f, justBelowHorizon.z, 1e-2f)

        val steep =
            TestViewport(
                position = Vec3(0f, 1.5f, 0f),
                orientation = ViewportFixture.orientation(pitch = Degrees(-80f)),
            )
        val nearFeet = SceneRayPicker.computePlacementPosition(steep.raysAt(540f, 1200f), AnchorKind.GROUND_6DOF)
        assertEquals(-1f, nearFeet.z, 1e-3f)
    }

    @Test
    fun crouchingOrWalkingNeverMovesGroundThatWasFound() {
        val ground = GroundReference.Fixed(Meters(-1.2f))
        val spot = Vec3(0.5f, -1.2f, -3f)

        for (camera in listOf(Vec3.ZERO, Vec3(0f, -0.8f, 0f), Vec3(2f, 0.3f, -1f))) {
            val towards = requireNotNull((spot - camera).toUnitOrNull())
            val placed =
                SceneRayPicker.computePlacementPosition(
                    rays = sharedRay(camera, towards),
                    anchorKind = AnchorKind.GROUND_6DOF,
                    ground = ground,
                )
            assertEquals(0f, spot.distanceTo(placed.toVec3()), 1e-2f, "From $camera it landed at $placed")
        }
    }

    @Test
    fun walkingAllowsPlacingCloserButKeepsTheFarLimit() {
        val ground = GroundReference.Fixed(Meters(-1.2f))
        val steep = sharedRay(Vec3.ZERO, requireNotNull(UnitVec3.fromOrNull(0f, -1.2f, -0.6f)))
        val feet = sharedRay(Vec3.ZERO, requireNotNull(UnitVec3.fromOrNull(0f, -1.2f, -0.05f)))
        val far = sharedRay(Vec3.ZERO, requireNotNull(UnitVec3.fromOrNull(0f, -1.2f, -40f)))
        val placed =
            listOf(steep, feet, far).map { rays ->
                SceneRayPicker.computePlacementPosition(rays, AnchorKind.GROUND_6DOF, ground = ground)
            }

        assertEquals(listOf(-0.6f, -0.3f, -15f), placed.map { (it.z * 100f).roundToInt() / 100f })
        placed.forEach { assertEquals(-1.2f, it.y, 1e-3f) }
    }

    @Test
    fun emptySkyTouchPicksNothingWhileAnObjectSitsAtTheCentre() {
        val viewport = TestViewport(position = Vec3(0f, 0.5f, 0f))
        val cube =
            PlacedObject(
                id = PlacedObjectId("cube"),
                assetId = AssetId.METER_CUBE,
                position = SceneOffsetMeters(0f, 0f, -4f),
            )

        assertEquals(cube.id, SceneRayPicker.pickObject(viewport.raysAt(540f, 1200f), listOf(cube)))
        assertNull(SceneRayPicker.pickObject(viewport.raysAt(540f, 200f), listOf(cube)))
    }

    @Test
    fun skyPlacementAndPickingAgreeWhenTheCameraIsAwayFromTheOrigin() {
        val viewport =
            TestViewport(
                position = Vec3(6f, 1.5f, -9f),
                orientation = ViewportFixture.orientation(yaw = Degrees(-25f), pitch = Degrees(15f)),
            )
        val transform =
            SceneTransform(
                heading = Degrees(50f),
                shiftX = Meters(40f),
                shiftZ = Meters(12f),
                skyTurn = Degrees(20f),
            )
        val touch = ViewportFixture.touch(300f, 700f)
        val rays = viewport.raysAt(touch)
        val placed = SceneRayPicker.computePlacementPosition(rays, AnchorKind.SKY_DOME_3DOF, transform)
        val bird = PlacedObject(id = PlacedObjectId("bird"), assetId = AssetId.BIRD, position = placed)

        assertEquals(12f, placed.toVec3().length(), 1e-3f)
        val drawnAt = viewport.projectSky(transform.toWorld(placed, AnchorKind.SKY_DOME_3DOF))
        assertEquals(touch.xPx, drawnAt.xPx, 1f)
        assertEquals(touch.yPx, drawnAt.yPx, 1f)
        assertEquals(bird.id, SceneRayPicker.pickObject(rays, listOf(bird), transform))
        assertNull(SceneRayPicker.pickObject(viewport.raysAt(900f, 1800f), listOf(bird), transform))
    }

    @Test
    fun insideTheFortOnlyWhatIsReallyUnderTheFingerIsPicked() {
        val fort = PlacedObject(PlacedObjectId("fort"), AssetId.SMALL_ROMAN_FORT, SceneOffsetMeters(0f, 0f, 0f))
        val cube = PlacedObject(PlacedObjectId("cube"), AssetId.METER_CUBE, SceneOffsetMeters(1f, 0f, 3f))
        val person = Vec3(0f, 1.5f, 6f)
        val picked = { target: Vec3 ->
            SceneRayPicker.pickObject(
                sharedRay(person, requireNotNull((target - person).toUnitOrNull())),
                listOf(fort, cube),
            )
        }

        assertEquals(cube.id, picked(Vec3(1f, 0.5f, 3f)))
        assertNull(picked(Vec3(0.2f, 0f, 5f)), "the ground of the yard is free")
        assertNull(picked(Vec3(0f, 20f, 5f)), "so is the sky above it")
        assertEquals(fort.id, picked(Vec3(-14f, 1.5f, 8f)), "its wall is not")
    }

    @Test
    fun aTurnedAndShrunkenFortIsHitWhereItIsDrawn() {
        val fort =
            PlacedObject(
                id = PlacedObjectId("fort"),
                assetId = AssetId.SMALL_ROMAN_FORT,
                position = SceneOffsetMeters(0f, 0f, 0f),
                yaw = Degrees(60f),
                scale = PositiveScale.clamped(0.5f),
            )
        val transform = SceneTransform(heading = Degrees(30f))
        val distanceFrom = { x: Float ->
            val towardsFort = if (x > 0f) -UnitVec3.UNIT_X else UnitVec3.UNIT_X
            SceneRayPicker.pick(sharedRay(Vec3(x, 1f, 0f), towardsFort), listOf(fort), transform)?.distance?.value
        }

        assertEquals(20.3f, requireNotNull(distanceFrom(-20f)), 0.1f, "through the gate up to the standard")
        assertEquals(12.9f, requireNotNull(distanceFrom(20f)), 0.1f, "up to the wall at the back")
    }

    private fun sharedRay(
        origin: Vec3,
        direction: UnitVec3,
    ): ViewportRays {
        val ray = CameraRay(origin = origin, direction = direction)
        return ViewportRays(world = ray, sky = ray)
    }
}
