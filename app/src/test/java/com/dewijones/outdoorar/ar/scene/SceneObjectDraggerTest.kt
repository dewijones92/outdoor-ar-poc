package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.TestViewport
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDragger
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SceneObjectDraggerTest {
    private val heading = Degrees(35f)
    private val viewport =
        TestViewport(
            position = Vec3(1f, 1.5f, 2f),
            orientation = ViewportFixture.orientation(pitch = Degrees(-15f)),
        )

    @Test
    fun groundDragKeepsHeightAndGrabOffsetWithCalibrationHeading() {
        val cubeWorld = Vec3(1f, 0.4f, -2f)
        val cube = objectAt(cubeWorld, AssetId.METER_CUBE)
        val grabPoint = cubeWorld + Vec3(0.3f, 0f, 0.2f)
        val dropPoint = grabPoint + Vec3(-1.1f, 0f, -1.5f)

        val grabRays = viewport.raysAt(viewport.projectWorld(grabPoint))
        val drag = requireNotNull(SceneObjectDragger.grab(grabRays, listOf(cube), heading))
        assertEquals(cube.id, drag.objectId)

        val held = requireNotNull(SceneObjectDragger.step(drag, cube, grabRays, heading).position)
        assertVecEquals(cubeWorld, sceneLocalToWorld(held))

        val dropRays = viewport.raysAt(viewport.projectWorld(dropPoint))
        val moved = requireNotNull(SceneObjectDragger.step(drag, cube, dropRays, heading).position)
        assertEquals(cube.position.y, moved.y, 0f)
        assertVecEquals(cubeWorld + (dropPoint - grabPoint), sceneLocalToWorld(moved))
    }

    @Test
    fun groundDragIgnoresTouchesAboveTheHorizonAndBeyondMaximumReach() {
        val cube = objectAt(Vec3(1f, 0.4f, -2f), AssetId.METER_CUBE)
        val grabRays = viewport.raysAt(viewport.projectWorld(Vec3(1f, 0.4f, -2f)))
        val drag = requireNotNull(SceneObjectDragger.grab(grabRays, listOf(cube), heading))

        val aboveHorizon = SceneObjectDragger.step(drag, cube, viewport.raysAt(540f, 100f), heading)
        assertNull(aboveHorizon.position)
        assertEquals(drag, aboveHorizon.drag)

        val tooFar = viewport.raysAt(viewport.projectWorld(Vec3(1f, 0.4f, -14f)))
        assertNull(SceneObjectDragger.step(drag, cube, tooFar, heading).position)

        val inReach = viewport.raysAt(viewport.projectWorld(Vec3(1f, 0.4f, -12f)))
        assertNotNull(SceneObjectDragger.step(drag, cube, inReach, heading).position)
    }

    @Test
    fun tallObjectGrabbedAboveTheHorizonDoesNotJumpOnceTheFingerReachesItsGround() {
        val towerWorld = Vec3(1f, 0.3f, -4f)
        val tower = objectAt(towerWorld, AssetId.WATCHTOWER)
        val topOfTower = viewport.raysAt(viewport.projectWorld(towerWorld + Vec3(0f, 2.4f, 0f)))
        val grabbed = requireNotNull(SceneObjectDragger.grab(topOfTower, listOf(tower), heading))
        assertNull(grabbed.groundGrabOffset)

        val firstGroundPoint = towerWorld + Vec3(0.5f, 0f, -3f)
        val firstRays = viewport.raysAt(viewport.projectWorld(firstGroundPoint))
        val first = SceneObjectDragger.step(grabbed, tower, firstRays, heading)
        assertVecEquals(towerWorld, sceneLocalToWorld(requireNotNull(first.position)))

        val nextRays = viewport.raysAt(viewport.projectWorld(firstGroundPoint + Vec3(1f, 0f, 2f)))
        val next = SceneObjectDragger.step(first.drag, tower, nextRays, heading)
        assertVecEquals(towerWorld + Vec3(1f, 0f, 2f), sceneLocalToWorld(requireNotNull(next.position)))
    }

    @Test
    fun skyDragKeepsDistanceAndFollowsTheFinger() {
        val birdSky = Vec3(0f, 2f, -9f)
        val bird = objectAt(birdSky, AssetId.BIRD)
        val grabRays = viewport.raysAt(viewport.projectSky(birdSky))
        val drag = requireNotNull(SceneObjectDragger.grab(grabRays, listOf(bird), heading))

        val target = ViewportFixture.touch(200f, 500f)
        val moved = requireNotNull(SceneObjectDragger.step(drag, bird, viewport.raysAt(target), heading).position)
        val drawnAt = viewport.projectSky(sceneLocalToWorld(moved))

        assertEquals(birdSky.length(), moved.toVec3().length(), 1e-3f)
        assertEquals(target.xPx, drawnAt.xPx, 1f)
        assertEquals(target.yPx, drawnAt.yPx, 1f)
    }

    @Test
    fun grabReturnsNullWhenNothingIsUnderTheFinger() {
        val cube = objectAt(Vec3(1f, 0.4f, -2f), AssetId.METER_CUBE)
        assertNull(SceneObjectDragger.grab(viewport.raysAt(540f, 100f), listOf(cube), heading))
    }

    private fun objectAt(
        worldPosition: Vec3,
        assetId: AssetId,
    ): PlacedObject =
        PlacedObject(
            id = PlacedObjectId("dragged"),
            assetId = assetId,
            position = SceneRayPicker.worldToSceneLocal(worldPosition, heading),
        )

    private fun sceneLocalToWorld(position: SceneOffsetMeters): Vec3 =
        SceneRayPicker.worldToSceneLocal(position.toVec3(), -heading).toVec3()

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals("Expected $expected but was $actual", 0f, expected.distanceTo(actual), 2e-2f)
    }
}
