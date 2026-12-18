package com.dewijones.outdoorar.ar.math

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceOrientationMathTest {
    @Test
    fun eulerAnglesComposeAsZThenXThenY() {
        val fromEuler = DeviceOrientationMath.fromEulerDegrees(alpha = 30.0, beta = 50.0, gamma = -20.0).quaternion
        val composed =
            UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Z, Degrees(30f).toRadians()) *
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, Degrees(50f).toRadians()) *
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, Degrees(-20f).toRadians())

        assertTrue(fromEuler.angularDistanceTo(composed) < Degrees(0.01f), "Was $fromEuler, expected $composed")
    }

    @Test
    fun anUprightPhoneWithAlphaZeroLooksNorthAndLevel() {
        val view = looking(DeviceOrientationMath.fromEulerDegrees(alpha = 0.0, beta = 90.0, gamma = 0.0))

        assertEquals(0f, view.yaw.value, 0.01f)
        assertEquals(0f, view.pitch.value, 0.01f)
    }

    @Test
    fun alphaTurnsTheViewAntiClockwiseSeenFromAbove() {
        val view = looking(DeviceOrientationMath.fromEulerDegrees(alpha = 90.0, beta = 90.0, gamma = 0.0))

        assertEquals(-90f, view.yaw.value, 0.01f)
    }

    @Test
    fun aCompassHeadingIsClockwiseFromNorth() {
        val east = looking(DeviceOrientationMath.fromCompassHeadingDegrees(90.0, beta = 90.0, gamma = 0.0))
        val south = looking(DeviceOrientationMath.fromCompassHeadingDegrees(180.0, beta = 90.0, gamma = 0.0))

        assertEquals(90f, east.yaw.value, 0.01f)
        assertEquals(180f, abs(south.yaw.value), 0.01f)
    }

    @Test
    fun tiltingTheTopTowardsTheSkyLooksUp() {
        val view = looking(DeviceOrientationMath.fromEulerDegrees(alpha = 0.0, beta = 120.0, gamma = 0.0))

        assertEquals(30f, view.pitch.value, 0.01f)
    }

    @Test
    fun aScreenAngleMapsToTheSameDisplayRotationAsAndroid() {
        assertEquals(DisplayRotation.ROTATION_90, DisplayRotation.fromDegrees(90))
        assertEquals(DisplayRotation.ROTATION_270, DisplayRotation.fromDegrees(-90))
    }

    private fun looking(rotation: SensorWorldRotation): YawPitch =
        RotationMath.extractYawPitch(RotationMath.toDisplayAligned(rotation, DisplayRotation.ROTATION_0))
}
