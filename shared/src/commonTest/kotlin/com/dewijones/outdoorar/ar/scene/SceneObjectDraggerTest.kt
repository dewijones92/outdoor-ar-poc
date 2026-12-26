package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.TestViewport
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.SceneDragStep
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDrag
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDragger
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SceneObjectDraggerTest {
    private val transform =
        SceneTransform(
            heading = Degrees(35f),
            shiftX = Meters(-6f),
            shiftZ = Meters(9f),
            skyTurn = Degrees(-20f),
        )
    private val camera = Vec3(1f, 1.5f, 2f)
    private val viewport =
        TestViewport(
            position = camera,
            orientation = ViewportFixture.orientation(pitch = Degrees(-15f)),
        )

    @Test
    fun tallObjectGrabbedAboveTheHorizonSwingsWithTheFingerAtTheSameDistanceAndHeight() {
        val tower = objectAt(fromCamera(bearing = 10f, distance = 6f, y = 0.3f), AssetId.WATCHTOWER)
        val drag = grab(tower, touchAt(bearing = 12f, pitch = 5f))

        val moved = step(drag, tower, touchAt(bearing = 32f, pitch = 5f))

        assertVecEquals(fromCamera(bearing = 30f, distance = 6f, y = 0.3f), worldPosition(moved))
        assertEquals(tower.position.y, requireNotNull(moved.position).y, 0f)
    }

    @Test
    fun tallObjectGrabbedAboveTheHorizonComesCloserWhenDraggedDown() {
        val tower = objectAt(fromCamera(bearing = 10f, distance = 6f, y = 0.3f), AssetId.WATCHTOWER)
        val drag = grab(tower, touchAt(bearing = 12f, pitch = 5f))

        val moved = step(drag, tower, touchAt(bearing = 12f, pitch = -5f))

        assertVecEquals(fromCamera(bearing = 10f, distance = 3.076f, y = 0.3f), worldPosition(moved))
    }

    @Test
    fun objectGrabbedAtItsBaseStaysUnderTheFinger() {
        val baseWorld = Vec3(1.2f, 0.3f, -3f)
        val cube = objectAt(baseWorld, AssetId.METER_CUBE)
        val drag = grab(cube, viewport.raysAt(viewport.projectWorld(baseWorld)))

        for (touch in listOf(ViewportFixture.touch(250f, 1700f), ViewportFixture.touch(800f, 1100f))) {
            val drawnAt = viewport.projectWorld(worldPosition(step(drag, cube, viewport.raysAt(touch))))
            assertEquals(touch.xPx, drawnAt.xPx, 1f)
            assertEquals(touch.yPx, drawnAt.yPx, 1f)
        }
    }

    @Test
    fun nothingMovesOnTheFirstStep() {
        val world = fromCamera(bearing = 10f, distance = 6f, y = 0.3f)
        val tower = objectAt(world, AssetId.WATCHTOWER)

        for (pitch in listOf(5f, -11.31f)) {
            val rays = touchAt(bearing = 12f, pitch = pitch)
            assertVecEquals(world, worldPosition(step(grab(tower, rays), tower, rays)))
        }
    }

    @Test
    fun distanceIsClampedAtTheHorizonAndAtTheFeet() {
        val tower = objectAt(fromCamera(bearing = 10f, distance = 6f, y = 0.3f), AssetId.WATCHTOWER)
        val drag = grab(tower, touchAt(bearing = 10f, pitch = 5f))

        val farthest = step(drag, tower, touchAt(bearing = 10f, pitch = 40f))
        assertVecEquals(fromCamera(bearing = 10f, distance = 15f, y = 0.3f), worldPosition(farthest))

        val nearest = step(drag, tower, touchAt(bearing = 10f, pitch = -80f))
        assertVecEquals(fromCamera(bearing = 10f, distance = 1f, y = 0.3f), worldPosition(nearest))
    }

    @Test
    fun whileWalkingAnObjectCanBeDraggedCloserThanWhenLookingAround() {
        val tower = objectAt(fromCamera(bearing = 10f, distance = 6f, y = 0.3f), AssetId.WATCHTOWER)
        val drag = grab(tower, touchAt(bearing = 10f, pitch = 5f))
        val ground = GroundReference.Fixed(Meters(0.3f))

        val nearest =
            SceneObjectDragger.step(drag, tower, touchAt(bearing = 10f, pitch = -80f), transform, ground)

        assertVecEquals(fromCamera(bearing = 10f, distance = 0.3f, y = 0.3f), worldPosition(nearest))
    }

    @Test
    fun objectAlreadyBeyondTheLimitDoesNotJumpInWhenGrabbed() {
        val world = fromCamera(bearing = 0f, distance = 17f, y = 0.3f)
        val tower = objectAt(world, AssetId.WATCHTOWER)
        val grabRays = touchAt(bearing = 0f, pitch = 2f)
        val drag = grab(tower, grabRays)

        assertVecEquals(world, worldPosition(step(drag, tower, grabRays)))
        assertVecEquals(world, worldPosition(step(drag, tower, touchAt(bearing = 0f, pitch = 30f))))
    }

    @Test
    fun objectRaisedNearOrAboveTheCameraMovesByBearingOnly() {
        for ((baseY, grabPitch) in listOf(3.5f to 28f, 1.3f to 0f)) {
            val cat = objectAt(fromCamera(bearing = 0f, distance = 4f, y = baseY), AssetId.CAT)
            val drag = grab(cat, touchAt(bearing = 0f, pitch = grabPitch))

            val moved = step(drag, cat, touchAt(bearing = 25f, pitch = -10f))

            assertVecEquals(fromCamera(bearing = 25f, distance = 4f, y = baseY), worldPosition(moved))
        }
    }

    @Test
    fun bearingWrapsAcrossTheHalfTurn() {
        val cube = objectAt(fromCamera(bearing = 175f, distance = 5f, y = 0.3f), AssetId.METER_CUBE)
        val drag = grab(cube, touchAt(bearing = 178f, pitch = -10f))

        val moved = step(drag, cube, touchAt(bearing = -172f, pitch = -10f))

        assertVecEquals(fromCamera(bearing = -175f, distance = 5f, y = 0.3f), worldPosition(moved))
    }

    @Test
    fun nearVerticalTouchIsIgnoredAndGrippingWaitsForAUsableBearing() {
        val world = fromCamera(bearing = 20f, distance = 0.5f, y = 0.3f)
        val cube = objectAt(world, AssetId.METER_CUBE)
        val drag = grab(cube, touchAt(bearing = 150f, pitch = -88f))
        assertNull(drag.groundGrip)
        assertNull(step(drag, cube, touchAt(bearing = -60f, pitch = -89f)).position)

        val usable = step(drag, cube, touchAt(bearing = 40f, pitch = -70f))
        assertVecEquals(world, worldPosition(usable))

        val turned = step(usable.drag, cube, touchAt(bearing = 70f, pitch = -70f))
        assertVecEquals(fromCamera(bearing = 50f, distance = 0.5f, y = 0.3f), worldPosition(turned))
    }

    @Test
    fun skyDragKeepsDistanceAndFollowsTheFinger() {
        val birdSky = Vec3(0f, 2f, -9f)
        val bird = objectAt(birdSky, AssetId.BIRD)
        val drag = grab(bird, viewport.raysAt(viewport.projectSky(birdSky)))

        val target = ViewportFixture.touch(200f, 500f)
        val moved = step(drag, bird, viewport.raysAt(target))
        val drawnAt = viewport.projectSky(worldPosition(moved, AnchorKind.SKY_DOME_3DOF))

        assertEquals(birdSky.length(), requireNotNull(moved.position).toVec3().length(), 1e-3f)
        assertEquals(target.xPx, drawnAt.xPx, 1f)
        assertEquals(target.yPx, drawnAt.yPx, 1f)
    }

    @Test
    fun grabReturnsNullWhenNothingIsUnderTheFinger() {
        val cube = objectAt(Vec3(1f, 0.4f, -2f), AssetId.METER_CUBE)
        assertNull(SceneObjectDragger.grab(viewport.raysAt(540f, 100f), listOf(cube), transform))
    }

    @Test
    fun theFortMovesOnlyOnceItIsSelectedAndThenByTheWallUnderTheFinger() {
        val middle = Vec3(camera.x, 0f, camera.z - 22f)
        val fort =
            PlacedObject(
                id = PlacedObjectId("fort"),
                assetId = AssetId.SMALL_ROMAN_FORT,
                position = transform.toLocal(middle, AnchorKind.GROUND_6DOF),
                yaw = -transform.heading,
            )
        val touch = touchAt(bearing = 22f, pitch = 0f)
        val distance = requireNotNull(SceneRayPicker.pick(touch, listOf(fort), transform)).distance.value
        assertEquals(8.4f, distance, 0.15f, "a tower of the gate")

        assertNull(SceneObjectDragger.grab(touch, listOf(fort), transform))
        val drag = requireNotNull(SceneObjectDragger.grab(touch, listOf(fort), transform, selectedId = fort.id))
        assertVecEquals(middle, worldPosition(step(drag, fort, touch)))

        val moved = step(drag, fort, touchAt(bearing = 35f, pitch = 0f))
        val heldBefore = fromCamera(bearing = 22f, distance = distance, y = 0f)
        val heldAfter = fromCamera(bearing = 35f, distance = distance, y = 0f)
        assertVecEquals(middle + heldAfter - heldBefore, worldPosition(moved))
    }

    private fun grab(
        placedObject: PlacedObject,
        rays: ViewportRays,
    ): SceneObjectDrag = requireNotNull(SceneObjectDragger.grab(rays, listOf(placedObject), transform))

    private fun step(
        drag: SceneObjectDrag,
        placedObject: PlacedObject,
        rays: ViewportRays,
    ): SceneDragStep = SceneObjectDragger.step(drag, placedObject, rays, transform)

    private fun touchAt(
        bearing: Float,
        pitch: Float,
    ): ViewportRays {
        val direction = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(bearing), Degrees(pitch))
        return ViewportRays(
            world = CameraRay(origin = camera, direction = direction),
            sky = CameraRay(origin = Vec3.ZERO, direction = direction),
        )
    }

    private fun fromCamera(
        bearing: Float,
        distance: Float,
        y: Float,
    ): Vec3 {
        val radians = Degrees(bearing).toRadians().value
        return Vec3(camera.x + sin(radians) * distance, y, camera.z - cos(radians) * distance)
    }

    private fun objectAt(
        worldPosition: Vec3,
        assetId: AssetId,
    ): PlacedObject =
        PlacedObject(
            id = PlacedObjectId("dragged"),
            assetId = assetId,
            position = transform.toLocal(worldPosition, assetId.defaultAnchorKind),
        )

    private fun worldPosition(
        step: SceneDragStep,
        anchorKind: AnchorKind = AnchorKind.GROUND_6DOF,
    ): Vec3 = transform.toWorld(requireNotNull(step.position), anchorKind)

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(0f, expected.distanceTo(actual), 1e-2f, "Expected $expected but was $actual")
    }
}
