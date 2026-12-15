package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class RotationMathTest {
    @Test
    fun unitQuaternionComposesOrthogonalRotationsCorrectly() {
        val rotY90 = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Degrees(90f).toRadians())
        val rotX90 = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(90f).toRadians())

        val combined = rotY90 * rotX90
        val rotated = combined.rotate(UnitVec3.FORWARD_NEG_Z)

        // First Rx(+90) maps -Z to +Y; then Ry(+90) keeps +Y at +Y.
        assertEquals(0f, rotated.x, 1e-4f)
        assertEquals(1f, rotated.y, 1e-4f)
        assertEquals(0f, rotated.z, 1e-4f)
    }

    @Test
    fun slerpTakesShortestPathAcrossAntipodalRepresentations() {
        val start = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Radians.ZERO)
        val endPositive = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Degrees(90f).toRadians())
        val endAntipodal =
            UnitQuaternion.fromNormalizedOrIdentity(
                -endPositive.x,
                -endPositive.y,
                -endPositive.z,
                -endPositive.w,
            )

        val midPositive = start.slerp(endPositive, 0.5f)
        val midAntipodal = start.slerp(endAntipodal, 0.5f)

        assertEquals(0f, midPositive.angularDistanceTo(midAntipodal).value, 1e-3f)
        assertEquals(45f, start.angularDistanceTo(midAntipodal).value, 1e-2f)
    }

    @Test
    fun slerpHandlesNearlyIdenticalInputsWithoutNaN() {
        val a = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Radians(0.0001f))
        val b = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Radians(0.0002f))

        val mid = a.slerp(b, 0.5f)

        assertTrue(!mid.x.isNaN() && !mid.y.isNaN() && !mid.z.isNaN() && !mid.w.isNaN())
        assertEquals(1f, mid.length(), 1e-5f)
    }

    @Test
    fun fromRotationVectorReconstructsMissingWComponent() {
        val halfAngle = (PI / 6.0).toFloat()
        val reconstructed = UnitQuaternion.fromRotationVector(0f, sin(halfAngle), 0f)

        assertEquals(cos(halfAngle), reconstructed.w, 1e-5f)
        assertEquals(1f, reconstructed.length(), 1e-5f)
    }

    @Test
    fun androidUprightPortraitFacingNorthMapsToOpenGlIdentityForward() {
        // Holding phone vertically facing North corresponds to Rx(+90 deg) in Android ENU sensor coordinates.
        val uprightNorthSensor =
            SensorWorldRotation(
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(90f).toRadians()),
            )

        val aligned =
            RotationMath.toDisplayAligned(
                sensorRotation = uprightNorthSensor,
                displayRotation = DisplayRotation.ROTATION_0,
            )
        val yawPitch = RotationMath.extractYawPitch(aligned)

        assertEquals(0f, yawPitch.yaw.value, 1e-3f)
        assertEquals(0f, yawPitch.pitch.value, 1e-3f)
    }

    @Test
    fun remapDisplayRotationCompensatesLandscape90And270Correctly() {
        val uprightNorth = UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(90f).toRadians())
        val landscape90Sensor =
            SensorWorldRotation(
                uprightNorth * UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Z, Degrees(90f).toRadians()),
            )
        val landscape270Sensor =
            SensorWorldRotation(
                uprightNorth * UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Z, Degrees(-90f).toRadians()),
            )

        val remapped90 = RotationMath.toDisplayAligned(landscape90Sensor, DisplayRotation.ROTATION_90)
        val remapped270 = RotationMath.toDisplayAligned(landscape270Sensor, DisplayRotation.ROTATION_270)

        assertEquals(0f, DisplayAlignedRotation.IDENTITY.angularDistanceTo(remapped90).value, 1e-3f)
        assertEquals(0f, DisplayAlignedRotation.IDENTITY.angularDistanceTo(remapped270).value, 1e-3f)
    }

    @Test
    fun applyYawNudgeShiftsYawWhilePreservingPitch() {
        val pitchedUp20 =
            DisplayAlignedRotation(
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(20f).toRadians()),
            )

        val nudged = RotationMath.applyYawNudge(pitchedUp20, yawOffset = Degrees(35f))
        val yawPitch = RotationMath.extractYawPitch(nudged)

        assertEquals(35f, yawPitch.yaw.value, 1e-2f)
        assertEquals(20f, yawPitch.pitch.value, 1e-2f)
    }

    @Test
    fun openGlViewMatrixIsOrthonormalAndMapsWorldForwardIntoCameraSpace() {
        val cameraFacingEast =
            DisplayAlignedRotation(
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Degrees(-90f).toRadians()),
            )
        val view = RotationMath.toOpenGlViewMatrix(cameraFacingEast)

        val col0 = Vec3(view[0], view[1], view[2])
        val col1 = Vec3(view[4], view[5], view[6])
        val col2 = Vec3(view[8], view[9], view[10])

        assertEquals(1f, col0.length(), 1e-5f)
        assertEquals(1f, col1.length(), 1e-5f)
        assertEquals(1f, col2.length(), 1e-5f)
        assertEquals(0f, col0.dot(col1), 1e-5f)
        assertEquals(0f, col1.dot(col2), 1e-5f)
        assertEquals(0f, col0.dot(col2), 1e-5f)
        assertEquals(1f, col0.cross(col1).dot(col2), 1e-5f)

        // World point +X (1, 0, 0) must project straight ahead along -Z in camera space.
        assertEquals(0f, view[0], 1e-4f)
        assertEquals(0f, view[1], 1e-4f)
        assertEquals(-1f, view[2], 1e-4f)
    }

    @Test
    fun angularDistanceIsZeroForEquivalentAntipodalQuaternions() {
        val axis = UnitVec3.require(Vec3(1f, 2f, -1f))
        val q = UnitQuaternion.fromAxisAngle(axis, Radians(1.1f))
        val negQ = UnitQuaternion.fromNormalizedOrIdentity(-q.x, -q.y, -q.z, -q.w)

        assertTrue(abs(q.angularDistanceTo(negQ).value) < 1e-3f)
    }
}
