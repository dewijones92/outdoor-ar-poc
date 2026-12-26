package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WalkAlignmentTest {
    private val lookingRight = TrackedPose(ViewportFixture.orientation(yaw = Degrees(90f)), Vec3.ZERO)

    @Test
    fun aStepForwardsGoesTheWayThePersonWasLookingWhenTheyStarted() {
        val device = TrackedPose(ViewportFixture.orientation(), Vec3(5f, 1f, 7f))
        val alignment = WalkAlignment.pairing(device = device, world = lookingRight)

        assertEquals(90f, alignment.turn.value, 0.01f)
        assertVecEquals(Vec3.ZERO, alignment.toWorld(device.position))
        assertVecEquals(Vec3(2f, 0f, 0f), alignment.toWorld(Vec3(5f, 1f, 5f)))
        assertVecEquals(Vec3(0f, 0.5f, 3f), alignment.toWorld(Vec3(8f, 1.5f, 7f)))
    }

    @Test
    fun theTurnIsRightHoweverThePhoneIsTilted() {
        val device = TrackedPose(ViewportFixture.orientation(yaw = Degrees(20f), pitch = Degrees(-70f)), Vec3.ZERO)
        val world = TrackedPose(ViewportFixture.orientation(yaw = Degrees(-130f), pitch = Degrees(-70f)), Vec3.ZERO)

        val alignment = WalkAlignment.pairing(device = device, world = world)

        assertEquals(-150f, alignment.turn.value, 0.05f)
        assertTrue(alignment.toWorld(device.orientation).angularDistanceTo(world.orientation) < Degrees(0.1f))
    }

    @Test
    fun theRealGroundLandsAtTheHeightLookingAroundAssumes() {
        val device = TrackedPose(ViewportFixture.orientation(), Vec3.ZERO)
        val alignment = WalkAlignment.pairing(device = device, world = lookingRight).withGroundAt(Meters(-1.5f))

        assertEquals(-1.2f, WalkAlignment.GROUND.height.value, 1e-4f)
        assertVecEquals(Vec3(3f, -1.2f, 0f), alignment.toWorld(Vec3(0f, -1.5f, -3f)))
        assertVecEquals(Vec3(0f, 0.3f, 0f), alignment.toWorld(Vec3.ZERO))
    }

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) = assertEquals(0f, expected.distanceTo(actual), 0.01f, "Expected $expected but was $actual")
}
