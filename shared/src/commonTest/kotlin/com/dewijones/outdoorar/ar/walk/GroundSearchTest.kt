package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class GroundSearchTest {
    private val camera = Vec3(1f, 0.2f, 1f)

    @Test
    fun onlyALevelSurfaceNearbyAndBelowTheCameraCountsAsGround() {
        val ahead = Vec3(1f, -1.2f, -1f)

        assertEquals(Meters(-1.2f), assertNotNull(sighting(ahead)).height)
        assertNotNull(sighting(ahead, normal = tilted(0.2f)))
        assertNull(sighting(ahead, normal = tilted(0.5f)), "A steep slope or a wall")
        assertNull(sighting(ahead, normal = -UnitVec3.UNIT_Y), "A ceiling faces down")
        assertNull(sighting(ahead.copy(y = 1.5f)), "Above the camera")
        assertNull(sighting(ahead.copy(y = 0f)), "Right under the phone")
        assertNull(sighting(ahead.copy(y = -4f)), "Down a floor")
        assertNull(sighting(ahead.copy(z = -6f)), "Too far to be measured well")
    }

    @Test
    fun oneSightingIsNotEnoughButSeveralThatAgreeAre() {
        val heights = listOf(-1.21f, -1.2f, -1.19f, -1.2f, -1.22f, -1.2f, -1.2f, -1.18f)
        var search = GroundSearch()
        heights.dropLast(1).forEachIndexed { index, height ->
            search = search.with(GroundSighting(Meters(height), index * 60.0))
            assertNull(search.lock, "Locked after ${index + 1}")
        }

        val lock = assertNotNull(search.with(GroundSighting(Meters(heights.last()), 420.0)).lock)

        assertEquals(-1.2f, lock.height.value, 1e-4f)
        assertEquals(8, lock.sightings)
    }

    @Test
    fun manySightingsInAnInstantAreNotTrustedYet() {
        val search = searchOf(List(20) { -1.2f }, everyMs = 16.0)

        assertNull(search.lock)
    }

    @Test
    fun aTableTopSeenFirstDelaysTheLockUntilItIsForgotten() {
        var search = searchOf(List(5) { -0.5f }, everyMs = 50.0)
        val lockedAt =
            (1..40).firstOrNull { step ->
                search = search.with(GroundSighting(Meters(-1.2f), 200.0 + step * 50.0))
                search.lock != null
            }

        assertEquals(21, lockedAt)
        assertEquals(-1.2f, assertNotNull(search.lock).height.value, 1e-4f)
    }

    private fun searchOf(
        heights: List<Float>,
        everyMs: Double,
    ): GroundSearch =
        heights.foldIndexed(GroundSearch()) { index, search, height ->
            search.with(GroundSighting(Meters(height), index * everyMs))
        }

    private fun sighting(
        point: Vec3,
        normal: UnitVec3 = UnitVec3.UNIT_Y,
    ): GroundSighting? = GroundSighting.ofOrNull(point, normal, camera, atMs = 0.0)

    private fun tilted(sideways: Float): UnitVec3 = assertNotNull(UnitVec3.fromOrNull(sideways, 1f, 0f))
}
