package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TwoRayTriangulatorTest {
    @Test
    fun triangulateRecoversExact12MeterTreeCatAnchorFromTwoMeterSideStep() {
        val trueTreeTarget = Vec3(0.5f, 3.2f, -12.0f)
        val poseA = Vec3(0f, 1.5f, 0f)
        val poseB = Vec3(2.0f, 1.5f, 0f)

        val rayA = CameraRay(origin = poseA, direction = (trueTreeTarget - poseA).normalized())
        val rayB = CameraRay(origin = poseB, direction = (trueTreeTarget - poseB).normalized())

        val result = TwoRayTriangulator.triangulate(rayA, rayB)

        assertTrue(result is TriangulationResult.Success)
        val success = result as TriangulationResult.Success
        assertEquals(trueTreeTarget.x, success.point.x, 1e-3f)
        assertEquals(trueTreeTarget.y, success.point.y, 1e-3f)
        assertEquals(trueTreeTarget.z, success.point.z, 1e-3f)
        assertEquals(2.0f, success.baselineMeters, 1e-3f)
        assertEquals(0f, success.raySeparationMeters, 1e-3f)
        assertTrue(success.parallaxAngleDegrees > 8f && success.parallaxAngleDegrees < 11f)
    }

    @Test
    fun triangulateHandlesNoisySkewRaysByReturningClosestMidpoint() {
        val targetA = Vec3(0f, 1.4f, -8.0f)
        val targetB = Vec3(0f, 1.6f, -8.0f)
        val poseA = Vec3(-1.0f, 1.4f, 0f)
        val poseB = Vec3(1.0f, 1.6f, 0f)

        val rayA = CameraRay(poseA, (targetA - poseA).normalized())
        val rayB = CameraRay(poseB, (targetB - poseB).normalized())

        val result = TwoRayTriangulator.triangulate(rayA, rayB)

        assertTrue(result is TriangulationResult.Success)
        val success = result as TriangulationResult.Success
        assertEquals(0f, success.point.x, 1e-3f)
        assertEquals(1.5f, success.point.y, 1e-3f)
        assertEquals(-8.0f, success.point.z, 1e-3f)
        assertEquals(0.2f, success.raySeparationMeters, 1e-3f)
    }

    @Test
    fun triangulateRejectsInsufficientBaselineForPureInPlaceRotation() {
        val target = Vec3(0f, 2.5f, -12.0f)
        val poseA = Vec3(0f, 1.5f, 0f)
        val poseB = Vec3(0.05f, 1.5f, 0f)

        val rayA = CameraRay(poseA, (target - poseA).normalized())
        val rayB = CameraRay(poseB, (target - poseB).normalized())

        val result = TwoRayTriangulator.triangulate(rayA, rayB, minBaselineMeters = 0.25f)

        assertTrue(result is TriangulationResult.InsufficientParallax)
        val insufficient = result as TriangulationResult.InsufficientParallax
        assertEquals(0.05f, insufficient.baselineMeters, 1e-4f)
    }

    @Test
    fun triangulateRejectsParallelRaysWithZeroParallax() {
        val rayA = CameraRay(Vec3(0f, 1.5f, 0f), Vec3(0f, 0f, -1f))
        val rayB = CameraRay(Vec3(2.0f, 1.5f, 0f), Vec3(0f, 0f, -1f))

        val result = TwoRayTriangulator.triangulate(rayA, rayB)

        assertTrue(result is TriangulationResult.InsufficientParallax)
        val insufficient = result as TriangulationResult.InsufficientParallax
        assertEquals(0f, insufficient.parallaxAngleDegrees, 1e-3f)
    }

    @Test
    fun triangulateRejectsDivergingRaysIntersectingBehindCameras() {
        val rayA = CameraRay(Vec3(-1f, 0f, 0f), Vec3(-0.3f, 0f, -1f).normalized())
        val rayB = CameraRay(Vec3(1f, 0f, 0f), Vec3(0.3f, 0f, -1f).normalized())

        val result = TwoRayTriangulator.triangulate(rayA, rayB)

        assertTrue(result is TriangulationResult.DivergingRays)
        val diverging = result as TriangulationResult.DivergingRays
        assertTrue(diverging.t1 < 0f && diverging.t2 < 0f)
    }

    @Test
    fun triangulateRejectsWildlySkewedRaysExceedingMaxSeparation() {
        val rayA = CameraRay(Vec3(-1f, 0f, 0f), Vec3(0.2f, 0f, -1f).normalized())
        val rayB = CameraRay(Vec3(1f, 4.0f, 0f), Vec3(-0.2f, 0f, -1f).normalized())

        val result = TwoRayTriangulator.triangulate(rayA, rayB, maxRaySeparationMeters = 1.0f)

        assertTrue(result is TriangulationResult.DivergingRays)
    }
}
