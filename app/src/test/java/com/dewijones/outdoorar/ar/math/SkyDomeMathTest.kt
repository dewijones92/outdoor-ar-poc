package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyDomeMathTest {
    @Test
    fun cardinalDirectionsMapToExpectedOpenGlUnitVectors() {
        val forward = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(0f), Degrees(0f))
        val right = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(90f), Degrees(0f))
        val back = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(180f), Degrees(0f))
        val left = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(-90f), Degrees(0f))
        val zenith = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(0f), Degrees(90f))
        val nadir = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(0f), Degrees(-90f))

        assertEquals(-1f, forward.z, 1e-5f)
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
                Degrees(0f) to Degrees(0f),
                Degrees(72f) to Degrees(-15f),
                Degrees(-60f) to Degrees(28f),
                Degrees(145f) to Degrees(20f),
                Degrees(-175f) to Degrees(-45f),
            )

        for ((azimuth, elevation) in samples) {
            val vec = SkyDomeMath.azimuthElevationToUnitSphere(azimuth, elevation)
            assertEquals(1f, vec.toVec3().length(), 1e-5f)
            val recovered = SkyDomeMath.unitSphereToAzimuthElevation(vec)
            assertEquals(azimuth.value, recovered.azimuth.value, 1e-3f)
            assertEquals(elevation.value, recovered.elevation.value, 1e-3f)
        }
    }

    @Test
    fun equirectangularUvCentersZeroAzimuthAtHalfUAndRoundTrips() {
        val center = SkyDomeMath.azimuthElevationToEquirectangularUv(Degrees(0f), Degrees(0f))
        assertEquals(0.5f, center.u, 1e-5f)
        assertEquals(0.5f, center.v, 1e-5f)

        val east = SkyDomeMath.azimuthElevationToEquirectangularUv(Degrees(90f), Degrees(0f))
        assertEquals(0.75f, east.u, 1e-5f)

        val bird = SkyDomeMath.azimuthElevationToEquirectangularUv(Degrees(300f), Degrees(28f))
        val recovered = SkyDomeMath.equirectangularUvToAzimuthElevation(bird.u, bird.v)
        assertEquals(-60f, recovered.azimuth.value, 1e-3f)
        assertEquals(28f, recovered.elevation.value, 1e-3f)
    }

    @Test
    fun offScreenBearingDetectsInViewAndWrappedAzimuthDirections() {
        val inView =
            SkyDomeMath.computeOffScreenBearing(
                viewerYaw = Degrees(5f),
                viewerPitch = Degrees(10f),
                targetAzimuth = Degrees(15f),
                targetElevation = Degrees(18f),
                horizontalFov = Degrees(60f),
                verticalFov = Degrees(75f),
            )
        assertTrue(inView.isInView)
        assertEquals(10f, inView.relativeYaw.value, 1e-3f)
        assertEquals(8f, inView.relativePitch.value, 1e-3f)

        val wrappedRight =
            SkyDomeMath.computeOffScreenBearing(
                viewerYaw = Degrees(170f),
                viewerPitch = Degrees(0f),
                targetAzimuth = Degrees(-140f),
                targetElevation = Degrees(0f),
            )
        assertFalse(wrappedRight.isInView)
        assertEquals(50f, wrappedRight.relativeYaw.value, 1e-3f)
    }
}
