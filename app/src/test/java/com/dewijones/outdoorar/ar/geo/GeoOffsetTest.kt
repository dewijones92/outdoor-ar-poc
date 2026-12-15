package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.CompassDirection
import com.dewijones.outdoorar.ar.scene.GeoOffset
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude
import org.junit.Assert.assertEquals
import org.junit.Test

class GeoOffsetTest {
    @Test
    fun latitudeAndLongitudeBecomeNorthAndEastMetresAtFiftyTwoNorth() {
        assertOffset(east = 0f, north = 111.195f, to = at(52.001, -4.0))
        assertOffset(east = 0f, north = -111.195f, to = at(51.999, -4.0))
        assertOffset(east = 68.459f, north = 0f, to = at(52.0, -3.999))
        assertOffset(east = -68.459f, north = 0f, to = at(52.0, -4.001))
    }

    @Test
    fun displacingByAnOffsetIsTheInverseOfMeasuringIt() {
        for ((east, north) in listOf(80f to 0f, -80f to 0f, 0f to 80f, 0f to -80f, 35f to -60f)) {
            val measured = GeoFixture.HOME.offsetTo(GeoFixture.fromHome(east = east, north = north))
            assertEquals(east, measured.east.value, 0.01f)
            assertEquals(north, measured.north.value, 0.01f)
        }
    }

    @Test
    fun offsetAcrossTheDateLineIsShort() {
        val offset = at(52.0, 179.9995).offsetTo(at(52.0, -179.9995))
        assertEquals(68.459f, offset.east.value, 0.05f)
    }

    @Test
    fun anObjectFiveMetresNorthIsOnTheLeftWhenTheWorldFacesEast() {
        val fiveNorth = GeoOffset(east = Meters.ZERO, north = Meters(5f))
        assertVecEquals(Vec3(-5f, 0f, 0f), fiveNorth.toWorld(worldNorth = Degrees(90f)))

        val fiveEast = GeoOffset(east = Meters(5f), north = Meters.ZERO)
        assertVecEquals(Vec3(0f, 0f, -5f), fiveEast.toWorld(worldNorth = Degrees(90f)))
    }

    @Test
    fun worldOffsetsTurnBackIntoTheSameEastAndNorth() {
        val offset = GeoOffset(east = Meters(12f), north = Meters(-7f))
        for (north in listOf(0f, 73f, 180f, -110f)) {
            val restored = GeoOffset.fromWorld(offset.toWorld(Degrees(north)), Degrees(north))
            assertEquals(12f, restored.east.value, 1e-3f)
            assertEquals(-7f, restored.north.value, 1e-3f)
        }
    }

    @Test
    fun directionIsNamedByTheNearestCompassPoint() {
        assertEquals(CompassDirection.NORTH, direction(east = 1f, north = 10f))
        assertEquals(CompassDirection.NORTH_EAST, direction(east = 10f, north = 9f))
        assertEquals(CompassDirection.EAST, direction(east = 10f, north = 0f))
        assertEquals(CompassDirection.SOUTH, direction(east = -1f, north = -10f))
        assertEquals(CompassDirection.WEST, direction(east = -10f, north = 1f))
        assertEquals(CompassDirection.NORTH_WEST, direction(east = -10f, north = 10f))
    }

    private fun direction(
        east: Float,
        north: Float,
    ): CompassDirection = GeoOffset(east = Meters(east), north = Meters(north)).direction

    private fun at(
        latitude: Double,
        longitude: Double,
    ): GeoOrigin = GeoOrigin(Latitude.clamped(latitude), Longitude.clamped(longitude))

    private fun assertOffset(
        east: Float,
        north: Float,
        to: GeoOrigin,
    ) {
        val offset = GeoFixture.HOME.offsetTo(to)
        assertEquals(east, offset.east.value, 0.05f)
        assertEquals(north, offset.north.value, 0.05f)
    }

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals("Expected $expected but was $actual", 0f, expected.distanceTo(actual), 1e-3f)
    }
}
