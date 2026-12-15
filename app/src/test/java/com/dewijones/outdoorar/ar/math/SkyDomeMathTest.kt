package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyDomeMathTest {
    @Test
    fun cardinalDirectionsMapToExpectedOpenGlUnitVectors() {
        val forward = SkyDomeMath.azimuthElevationToUnitSphere(0f, 0f)
        val right = SkyDomeMath.azimuthElevationToUnitSphere(90f, 0f)
        val back = SkyDomeMath.azimuthElevationToUnitSphere(180f, 0f)
        val left = SkyDomeMath.azimuthElevationToUnitSphere(-90f, 0f)
        val zenith = SkyDomeMath.azimuthElevationToUnitSphere(0f, 90f)
        val nadir = SkyDomeMath.azimuthElevationToUnitSphere(0f, -90f)

        assertEquals(Vec3(0f, 0f, -1f).z, forward.z, 1e-5f)
        assertEquals(1f, right.x, 1e-5f)
        assertEquals(1f, back.z, 1e-5f)
        assertEquals(-1f, left.x, 1e-5f)
        assertEquals(1f, zenith.y, 1e-5f)
        assertEquals(-1f, nadir.y, 1e-5f)
    }

    @Test
    fun unitSphereRoundTripPreservesAzimuthAndElevation() {
        val samples =
            listOf(
                0f to 0f,
                72f to -15f,
                -60f to 28f,
                145f to 20f,
                -175f to -45f,
            )

        for ((azimuth, elevation) in samples) {
            val vec = SkyDomeMath.azimuthElevationToUnitSphere(azimuth, elevation)
            assertEquals(1f, vec.length(), 1e-5f)
            val (recoveredAz, recoveredEl) = SkyDomeMath.unitSphereToAzimuthElevation(vec)
            assertEquals(azimuth, recoveredAz, 1e-3f)
            assertEquals(elevation, recoveredEl, 1e-3f)
        }
    }

    @Test
    fun equirectangularUvCentersZeroAzimuthAtHalfUAndRoundTrips() {
        val center = SkyDomeMath.azimuthElevationToEquirectangularUv(0f, 0f)
        assertEquals(0.5f, center.u, 1e-5f)
        assertEquals(0.5f, center.v, 1e-5f)

        val east = SkyDomeMath.azimuthElevationToEquirectangularUv(90f, 0f)
        assertEquals(0.75f, east.u, 1e-5f)

        val bird = SkyDomeMath.azimuthElevationToEquirectangularUv(300f, 28f)
        val (recoveredAz, recoveredEl) = SkyDomeMath.equirectangularUvToAzimuthElevation(bird.u, bird.v)
        assertEquals(-60f, recoveredAz, 1e-3f)
        assertEquals(28f, recoveredEl, 1e-3f)
    }

    @Test
    fun offScreenBearingDetectsInViewAndWrappedAzimuthDirections() {
        val inView =
            SkyDomeMath.computeOffScreenBearing(
                viewerYawDegrees = 5f,
                viewerPitchDegrees = 10f,
                targetAzimuthDegrees = 15f,
                targetElevationDegrees = 18f,
                horizontalFovDegrees = 60f,
                verticalFovDegrees = 75f,
            )
        assertTrue(inView.isInView)
        assertEquals(10f, inView.relativeYawDegrees, 1e-3f)
        assertEquals(8f, inView.relativePitchDegrees, 1e-3f)

        val wrappedRight =
            SkyDomeMath.computeOffScreenBearing(
                viewerYawDegrees = 170f,
                viewerPitchDegrees = 0f,
                targetAzimuthDegrees = -140f,
                targetElevationDegrees = 0f,
            )
        assertFalse(wrappedRight.isInView)
        assertEquals(50f, wrappedRight.relativeYawDegrees, 1e-3f)
    }
}
