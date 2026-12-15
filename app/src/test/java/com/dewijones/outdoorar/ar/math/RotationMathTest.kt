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
    fun normalizeQuaternionProducesUnitLengthAndHandlesZeroSafely() {
        val normalized = RotationMath.normalizeQuaternion(Quaternion(2f, -3f, 6f, 4f))
        assertEquals(1f, normalized.length(), 1e-5f)

        val zeroFallback = RotationMath.normalizeQuaternion(Quaternion(0f, 0f, 0f, 0f))
        assertEquals(Quaternion.IDENTITY, zeroFallback)
    }

    @Test
    fun multiplyQuaternionsComposesOrthogonalRotationsCorrectly() {
        val rotY90 = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (PI / 2.0).toFloat())
        val rotX90 = Quaternion.fromAxisAngle(Vec3.UNIT_X, (PI / 2.0).toFloat())

        val combined = RotationMath.multiplyQuaternions(rotY90, rotX90)
        val rotated = combined.rotate(Vec3(0f, 0f, -1f))

        // First Rx(+90) maps -Z to +Y; then Ry(+90) keeps +Y at +Y.
        assertEquals(0f, rotated.x, 1e-4f)
        assertEquals(1f, rotated.y, 1e-4f)
        assertEquals(0f, rotated.z, 1e-4f)
    }

    @Test
    fun slerpQuaternionTakesShortestPathAcrossAntipodalRepresentations() {
        val start = Quaternion.fromAxisAngle(Vec3.UNIT_Y, 0f)
        val endPositive = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (PI / 2.0).toFloat())
        val endAntipodal = Quaternion(-endPositive.x, -endPositive.y, -endPositive.z, -endPositive.w)

        val midPositive = RotationMath.slerpQuaternion(start, endPositive, 0.5f)
        val midAntipodal = RotationMath.slerpQuaternion(start, endAntipodal, 0.5f)

        assertEquals(0f, RotationMath.angularDistanceDegrees(midPositive, midAntipodal), 1e-3f)
        assertEquals(45f, RotationMath.angularDistanceDegrees(start, midAntipodal), 1e-2f)
    }

    @Test
    fun slerpQuaternionHandlesNearlyIdenticalInputsWithoutNaN() {
        val a = Quaternion.fromAxisAngle(Vec3.UNIT_Y, 0.0001f)
        val b = Quaternion.fromAxisAngle(Vec3.UNIT_Y, 0.0002f)

        val mid = RotationMath.slerpQuaternion(a, b, 0.5f)

        assertTrue(!mid.x.isNaN() && !mid.y.isNaN() && !mid.z.isNaN() && !mid.w.isNaN())
        assertEquals(1f, mid.length(), 1e-5f)
    }

    @Test
    fun rotationVectorToQuaternionReconstructsMissingWComponent() {
        val halfAngle = (PI / 6.0).toFloat()
        val rx = 0f
        val ry = sin(halfAngle)
        val rz = 0f

        val reconstructed = RotationMath.rotationVectorToQuaternion(rx, ry, rz)

        assertEquals(cos(halfAngle), reconstructed.w, 1e-5f)
        assertEquals(1f, reconstructed.length(), 1e-5f)
    }

    @Test
    fun androidUprightPortraitFacingNorthMapsToOpenGlIdentityForward() {
        // Holding phone vertically facing North corresponds to Rx(+90 deg) in Android ENU sensor coordinates.
        val uprightNorthSensor = Quaternion.fromAxisAngle(Vec3.UNIT_X, (PI / 2.0).toFloat())

        val glWorldFromCamera =
            RotationMath.androidRotationVectorToOpenGlWorld(
                sensorQuaternion = uprightNorthSensor,
                displayRotationDegrees = 0,
            )
        val yawPitch = RotationMath.extractYawPitchDegrees(glWorldFromCamera)

        assertEquals(0f, yawPitch.yawDegrees, 1e-3f)
        assertEquals(0f, yawPitch.pitchDegrees, 1e-3f)
    }

    @Test
    fun remapDisplayRotationCompensatesLandscape90And270Correctly() {
        val uprightNorthSensor = Quaternion.fromAxisAngle(Vec3.UNIT_X, (PI / 2.0).toFloat())
        val landscape90Sensor = uprightNorthSensor * Quaternion.fromAxisAngle(Vec3.UNIT_Z, (PI / 2.0).toFloat())
        val landscape270Sensor = uprightNorthSensor * Quaternion.fromAxisAngle(Vec3.UNIT_Z, (-PI / 2.0).toFloat())

        val remapped90 = RotationMath.androidRotationVectorToOpenGlWorld(landscape90Sensor, 90)
        val remapped270 = RotationMath.androidRotationVectorToOpenGlWorld(landscape270Sensor, 270)

        assertEquals(0f, RotationMath.angularDistanceDegrees(Quaternion.IDENTITY, remapped90), 1e-3f)
        assertEquals(0f, RotationMath.angularDistanceDegrees(Quaternion.IDENTITY, remapped270), 1e-3f)
    }

    @Test
    fun applyYawNudgeShiftsYawWhilePreservingPitch() {
        val pitchedUp20 = Quaternion.fromAxisAngle(Vec3.UNIT_X, (20.0 * PI / 180.0).toFloat())

        val nudged = RotationMath.applyYawNudge(pitchedUp20, yawOffsetDegrees = 35f)
        val yawPitch = RotationMath.extractYawPitchDegrees(nudged)

        assertEquals(35f, yawPitch.yawDegrees, 1e-2f)
        assertEquals(20f, yawPitch.pitchDegrees, 1e-2f)
    }

    @Test
    fun openGlViewMatrixIsOrthonormalAndMapsWorldForwardIntoCameraSpace() {
        // Camera turned +90 deg right (looking toward +X in world space).
        val cameraFacingEast = Quaternion.fromAxisAngle(Vec3.UNIT_Y, (-PI / 2.0).toFloat())
        val view = RotationMath.quaternionToOpenGlViewMatrix(cameraFacingEast)

        // Verify upper-left 3x3 columns are unit length and mutually orthogonal.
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

        // A world point along +X (1, 0, 0) must project straight ahead along -Z in camera space.
        val camSpaceX = view[0] * 1f
        val camSpaceY = view[1] * 1f
        val camSpaceZ = view[2] * 1f
        assertEquals(0f, camSpaceX, 1e-4f)
        assertEquals(0f, camSpaceY, 1e-4f)
        assertEquals(-1f, camSpaceZ, 1e-4f)
    }

    @Test
    fun angularDistanceIsZeroForEquivalentAntipodalQuaternions() {
        val q = Quaternion.fromAxisAngle(Vec3(1f, 2f, -1f), 1.1f)
        val negQ = Quaternion(-q.x, -q.y, -q.z, -q.w)

        assertTrue(abs(RotationMath.angularDistanceDegrees(q, negQ)) < 1e-3f)
    }
}
