package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WalkAroundTest {
    private val walk = WalkAround()
    private val lookAround = ViewportFixture.orientation(yaw = Degrees(30f))
    private var nowMs = 0.0

    @Test
    fun theWorldStaysWhereItWasWhenTheWalkStarts() {
        startWalking()

        val view = view()
        assertTrue(view.isTracked)
        assertVecEquals(Vec3.ZERO, view.pose.position)
        assertAngle(0f, view.pose.orientation, lookAround)
        assertIs<WalkPhase.FindingGround>(walk.phase)
    }

    @Test
    fun nothingIsShownUntilThePhoneKnowsWhereItIs() {
        walk.dispatch(WalkAction.StartRequested(WalkSource.WebXr))
        frame(position = null)

        assertNull(walk.view)
        assertEquals(WalkPhase.Starting(), walk.phase)
    }

    @Test
    fun findingTheGroundPutsItWhereTheSceneExpectsIt() {
        startWalking()
        findGround(height = -1.5f)

        assertIs<WalkPhase.Walking>(walk.phase)
        assertEquals(0.3f, view().pose.position.y, 1e-3f)
        assertVecEquals(Vec3(0f, 0.3f, 0f), view().pose.position)
        walk.groundHit(Vec3(0f, -0.7f, -1f), UnitVec3.UNIT_Y, nowMs)
        frame(position = Vec3(0f, -0.6f, 0f))
        assertEquals(-0.3f, view().pose.position.y, 1e-3f, "Crouching lowers the camera, not the ground")
    }

    @Test
    fun aHitBeforeThePhoneIsTrackedIsIgnored() {
        walk.dispatch(WalkAction.StartRequested(WalkSource.WebXr))
        repeat(30) { index -> walk.groundHit(Vec3(0f, -1.5f, -1f), UnitVec3.UNIT_Y, index * 50.0) }

        assertEquals(WalkPhase.Starting(), walk.phase)
    }

    @Test
    fun normalTrackingIsNeverSmoothed() {
        startWalking()

        frame(position = Vec3(0f, 0f, -0.4f), yaw = 12f)

        assertVecEquals(Vec3(0.2f, 0f, -0.346f), view().pose.position)
        assertAngle(0f, view().pose.orientation, ViewportFixture.orientation(yaw = Degrees(42f)))
    }

    @Test
    fun whenTrackIsLostThePlaceIsHeldAndTheGyroTurnsTheView() {
        startWalking()
        frame(position = Vec3(0f, 0f, -1f), gyroYaw = 100f)
        val before = view().pose

        frame(position = null, gyroYaw = 125f)

        assertIs<WalkPhase.TrackingLost>(walk.phase)
        assertFalse(view().isTracked)
        assertVecEquals(before.position, view().pose.position)
        assertAngle(25f, view().pose.orientation, before.orientation)
        assertEquals(25f, turnedBy(before.orientation), 0.1f)
    }

    @Test
    fun anEstimatedPlaceCountsAsLost() {
        startWalking()
        frame(position = Vec3(0f, 0f, -1f), gyroYaw = 0f)

        frame(position = Vec3(4f, 0f, 4f), gyroYaw = 0f, isPositionKnown = false)

        assertIs<WalkPhase.TrackingLost>(walk.phase)
        assertEquals(1f, view().pose.position.length(), 1e-3f)
    }

    @Test
    fun withASilentGyroTheLastViewIsHeldOrTurnsWithTheDevice() {
        startWalking(gyroYaw = null)
        frame(position = Vec3(0f, 0f, -1f), gyroYaw = null)
        val before = view().pose

        frame(position = null, gyroYaw = null)
        assertEquals(before.orientation, view().pose.orientation)
        assertEquals(before.position, view().pose.position)

        frame(position = Vec3(9f, 0f, 9f), yaw = 20f, gyroYaw = null, isPositionKnown = false)
        assertEquals(20f, turnedBy(before.orientation), 0.1f)
        assertVecEquals(before.position, view().pose.position)
    }

    @Test
    fun aGyroThatStartsWhileLostNeverTurnsTheViewByItself() {
        startWalking(gyroYaw = null)
        val before = view().pose
        frame(position = null, gyroYaw = 200f)
        assertAngle(0f, view().pose.orientation, before.orientation)

        frame(position = null, gyroYaw = 210f)
        assertEquals(10f, turnedBy(before.orientation), 0.1f)
    }

    @Test
    fun recoveringGlidesBackInsteadOfJumping() {
        startWalking(gyroYaw = 0f)
        frame(position = null, gyroYaw = 0f)

        frame(position = Vec3(0f, 0f, -1f), gyroYaw = 0f)
        val firstStep = view().pose.position.length()
        assertTrue(firstStep in 0.05f..0.5f, "Moved $firstStep m in one frame")
        repeat(30) { frame(position = Vec3(0f, 0f, -1f), gyroYaw = 0f) }

        assertEquals(1f, view().pose.position.length(), 1e-3f)
        assertTrue(view().isTracked)
    }

    @Test
    fun whenTheDevicesOwnSpaceJumpsTheWorldDoesNot() {
        startWalking()
        findGround(height = -1.5f)
        frame(position = Vec3(0f, 0f, -2f))
        val before = view().pose

        walk.dispatch(WalkAction.SpaceMoved)
        frame(position = Vec3(50f, 3f, 20f), yaw = 77f)

        assertVecEquals(before.position, view().pose.position)
        assertAngle(0f, view().pose.orientation, before.orientation)
        assertIs<WalkPhase.FindingGround>(walk.phase)
    }

    @Test
    fun lookingAroundCanGoOnInTheSameDirectionAfterwards() {
        startWalking(gyroYaw = -40f)
        frame(position = Vec3.ZERO, yaw = 15f, gyroYaw = -20f)
        val gyro = ViewportFixture.orientation(yaw = Degrees(-20f))

        val turn = assertNotNull(walk.lookAroundTurn)

        assertEquals(65f, turn.value, 0.05f)
        assertAngle(0f, RotationMath.applyYawNudge(gyro, turn), view().pose.orientation)
    }

    @Test
    fun nothingIsLeftOverWhenTheWalkIsOver() {
        startWalking()
        findGround(height = -1.5f)
        walk.dispatch(WalkAction.SessionEnded)

        assertNull(walk.view)
        assertNull(walk.lookAroundTurn)
        frame(position = Vec3(1f, 1f, 1f))
        assertNull(walk.view, "A late frame must not bring the walk back")

        startWalking()
        assertVecEquals(Vec3.ZERO, view().pose.position)
        assertIs<WalkPhase.FindingGround>(walk.phase)
    }

    @Test
    fun theDiarySaysWhatHappenedAtMostOnceASecond() {
        startWalking()
        findGround(height = -1.5f)
        val first = assertNotNull(walk.diary.take(1_000.0, view().pose))

        assertTrue(first.contains("phase=starting source=webxr; aligned turn_deg=30.00; phase=finding-ground"), first)
        assertTrue(first.contains("phase=walking ground_height_m=-1.50 hits="), first)
        assertTrue(first.endsWith("right_m=0.00 up_m=0.30 ahead_m=0.00"), first)
        frame(position = null)
        assertNull(walk.diary.take(1_500.0, view().pose))
        assertTrue(assertNotNull(walk.diary.take(2_000.0, pose = null)).startsWith("phase=tracking-lost"))
        assertNull(walk.diary.take(3_000.0, pose = null))
    }

    private fun startWalking(gyroYaw: Float? = 0f) {
        walk.dispatch(WalkAction.StartRequested(WalkSource.WebXr))
        frame(position = Vec3.ZERO, gyroYaw = gyroYaw)
    }

    private fun findGround(height: Float) {
        repeat(12) {
            frame(position = Vec3.ZERO)
            walk.groundHit(Vec3(0f, height, -1f), UnitVec3.UNIT_Y, nowMs)
        }
    }

    private fun frame(
        position: Vec3?,
        yaw: Float = 0f,
        gyroYaw: Float? = 0f,
        isPositionKnown: Boolean = true,
    ) {
        nowMs += 50.0
        val camera =
            position?.let {
                DeviceCamera(
                    pose = TrackedPose(ViewportFixture.orientation(yaw = Degrees(yaw)), it),
                    projection = ViewportFixture.projection(),
                    isPositionKnown = isPositionKnown,
                )
            }
        val gyro = gyroYaw?.let { ViewportFixture.orientation(yaw = Degrees(it)) }
        walk.frame(WalkFrame(camera, lookAround, gyro, nowMs))
    }

    private fun view(): WalkView = assertNotNull(walk.view)

    private fun turnedBy(before: DisplayAlignedRotation): Float =
        RotationMath.headingBetween(reference = view().pose.orientation, tracked = before).value

    private fun assertAngle(
        expected: Float,
        first: DisplayAlignedRotation,
        second: DisplayAlignedRotation,
    ) = assertEquals(expected, first.angularDistanceTo(second).value, 0.1f)

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) = assertEquals(0f, expected.distanceTo(actual), 0.01f, "Expected $expected but was $actual")
}
