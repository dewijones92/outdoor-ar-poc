package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EighthWallCameraTest {
    @Test
    fun aQuarterTurnToTheLeftInTheEngineIsAQuarterTurnToTheLeftHere() {
        val half = sqrt(0.5f)
        val left = DisplayAlignedRotation(assertNotNull(UnitQuaternion.fromComponentsOrNull(0f, half, 0f, half)))

        val ahead = left.quaternion.rotate(Vec3(0f, 0f, -1f))

        assertEquals(0f, ahead.distanceTo(Vec3(-1f, 0f, 0f)), 1e-3f, "The camera looks along $ahead")
        assertEquals(-90f, RotationMath.extractYawPitch(left).yaw.value, 0.1f)
    }

    @Test
    fun onlyNormalTrackingKnowsThePlace() {
        assertTrue(assertNotNull(camera(status = "NORMAL")).isPositionKnown)
        listOf("LIMITED", "INITIALIZING", "", "normal").forEach { status ->
            assertFalse(assertNotNull(camera(status = status)).isPositionKnown, "status=$status")
        }
    }

    @Test
    fun aFrameThatCannotBeRightIsNoFrame() {
        val mirrored = ViewportFixture.projection().also { it[11] = 1f }

        assertNull(camera(projection = FloatArray(16)))
        assertNull(camera(projection = FloatArray(9) { 1f }))
        assertNull(camera(projection = mirrored))
        assertNull(camera(projection = ViewportFixture.projection().also { it[0] = Float.NaN }))
        assertNull(camera(position = Vec3(0f, Float.NaN, 0f)))
    }

    @Test
    fun theGroundAheadIsWhereTheMiddleOfTheViewMeetsHeightZero() {
        val halfwayDown = pose(pitch = -45f, position = Vec3(1f, 1.5f, 2f))

        val ground = assertNotNull(EighthWallCamera.groundAheadOrNull(halfwayDown))

        assertEquals(0f, ground.distanceTo(Vec3(1f, 0f, 0.5f)), 1e-3f, "The ground is at $ground")
        val toTheRight = pose(yaw = 90f, pitch = -45f, position = Vec3(0f, 1.5f, 0f))
        val right = assertNotNull(EighthWallCamera.groundAheadOrNull(toTheRight))
        assertEquals(0f, right.distanceTo(Vec3(1.5f, 0f, 0f)), 1e-3f, "The ground is at $right")
    }

    @Test
    fun lookingAheadOrUpOrFromBelowSeesNoGround() {
        val standing = Vec3(0f, 1.5f, 0f)

        listOf(0f, 30f, -1f).forEach { pitch ->
            assertNull(EighthWallCamera.groundAheadOrNull(pose(pitch = pitch, position = standing)), "pitch=$pitch")
        }
        assertNull(EighthWallCamera.groundAheadOrNull(pose(pitch = -45f, position = Vec3(0f, -0.2f, 0f))))
    }

    @Test
    fun theCameraStartsAboveTheGroundBecauseTheEngineNeedsAHeight() {
        assertTrue(EighthWallCamera.START_HEIGHT.value > 0f)
    }

    private fun camera(
        status: String = "NORMAL",
        projection: FloatArray = ViewportFixture.projection(),
        position: Vec3 = Vec3(0f, 1.5f, 0f),
    ): DeviceCamera? = EighthWallCamera.ofOrNull(pose(position = position), projection, EighthWallTracking.of(status))

    private fun pose(
        yaw: Float = 0f,
        pitch: Float = 0f,
        position: Vec3,
    ): TrackedPose = TrackedPose(ViewportFixture.orientation(yaw = Degrees(yaw), pitch = Degrees(pitch)), position)
}
