package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewportCameraTest {
    private val position = Vec3(2.5f, 1.4f, -3f)
    private val orientation = ViewportFixture.orientation(yaw = Degrees(40f), pitch = Degrees(-20f))

    @Test
    fun centreTouchMatchesCameraForward() {
        val viewport = TestViewport(position = position, orientation = orientation)
        val rays = viewport.raysAt(ViewportFixture.WIDTH_PX / 2f, ViewportFixture.HEIGHT_PX / 2f)
        val forward = orientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z).toVec3()

        assertVecEquals(forward, rays.world.direction.toVec3(), 1e-4f)
        assertVecEquals(forward, rays.sky.direction.toVec3(), 1e-4f)
        assertVecEquals(position, rays.world.origin, 1e-4f)
        assertEquals(Vec3.ZERO, rays.sky.origin)
    }

    @Test
    fun rayThroughProjectedPixelPassesThroughWorldPointWithOffCentreProjection() {
        val viewport =
            TestViewport(
                position = position,
                orientation = orientation,
                projection = ViewportFixture.projection(offCentreX = 0.08f, offCentreY = -0.05f),
            )
        val forward = orientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z)
        val right = orientation.quaternion.rotate(UnitVec3.UNIT_X)
        val up = orientation.quaternion.rotate(UnitVec3.UNIT_Y)
        val worldPoints =
            listOf(
                position + forward * 5f,
                position + forward * 5f + right * 1.2f + up * 2f,
                position + forward * 9f + right * -2f + up * -4f,
            )

        for (worldPoint in worldPoints) {
            val ray = viewport.raysAt(viewport.projectWorld(worldPoint)).world
            val toPoint = worldPoint - ray.origin
            val along = ray.direction.dot(toPoint)
            val miss = (toPoint - ray.direction * along).length()
            assertTrue("Point must be in front of the camera, along=$along", along > 0f)
            assertEquals("Ray misses $worldPoint by $miss m", 0f, miss, 5e-3f)
        }
    }

    @Test
    fun keepsTheMatricesItWasBuiltFromWhenTheRendererReusesItsArrays() {
        val projection = ViewportFixture.projection()
        val worldView = ViewportFixture.view(orientation, position)
        val skyView = ViewportFixture.view(orientation)
        val camera = ViewportCamera(projection, worldView, skyView)
        val touch = ViewportFixture.touch(250f, 900f)
        val before = camera.raysThrough(touch)

        projection.fill(0f)
        worldView.fill(0f)
        skyView.fill(0f)

        assertEquals(before, camera.raysThrough(touch))
    }

    @Test
    fun returnsNoRayForDegenerateProjection() {
        val camera =
            ViewportCamera(
                projection = FloatArray(16),
                worldView = ViewportFixture.view(orientation, position),
                skyView = ViewportFixture.view(orientation),
            )
        assertNull(camera.raysThrough(ViewportFixture.touch(250f, 900f)))
    }

    @Test
    fun groundFacingIsTheAzimuthAheadEvenWhenLookingStraightDownOrUp() {
        for (pitch in listOf(-89.9f, -80f, -20f, 0f, 45f, 89.9f)) {
            val tilted = ViewportFixture.orientation(yaw = Degrees(40f), pitch = Degrees(pitch))
            val camera =
                ViewportCamera(
                    projection = ViewportFixture.projection(),
                    worldView = ViewportFixture.view(tilted, position),
                    skyView = ViewportFixture.view(tilted),
                )
            assertEquals("pitch $pitch", 40f, camera.groundFacing().value, 0.1f)
        }
    }

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
        tolerance: Float,
    ) {
        assertEquals("Expected $expected but was $actual", 0f, expected.distanceTo(actual), tolerance)
    }
}
