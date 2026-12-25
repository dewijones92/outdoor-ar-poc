package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SphereGeometryTest {
    @Test
    fun allNonDegenerateTrianglesFaceInwardTowardCameraAtOrigin() {
        val geometry = SphereGeometry(latitudeBands = 16, longitudeBands = 32, radius = 1f)

        var checkedTriangles = 0
        geometry.indices.toList().chunked(3).forEachIndexed { triangle, (a, b, c) ->
            val v0 = geometry.position(a.toInt())
            val v1 = geometry.position(b.toInt())
            val v2 = geometry.position(c.toInt())
            val normal = (v1 - v0).cross(v2 - v0)
            if (normal.length() > 1e-6f) {
                val towardCentre = -((v0 + v1 + v2) * (1f / 3f))
                assertTrue(
                    normal.dot(towardCentre) > 0f,
                    "Triangle $triangle faces outward and would be backface-culled",
                )
                checkedTriangles++
            }
        }

        assertTrue(checkedTriangles > 500, "Only $checkedTriangles triangles were checked")
    }

    @Test
    fun knownDirectionsShowTheKnownPartsOfThePicture() {
        val geometry = SphereGeometry()

        assertUv(0.5f, 0.5f, geometry.uvToward(Vec3(0f, 0f, -1f)))
        assertUv(0.75f, 0.5f, geometry.uvToward(Vec3(1f, 0f, 0f)))
        assertUv(0.25f, 0.5f, geometry.uvToward(Vec3(-1f, 0f, 0f)))
        assertEquals(0f, geometry.uvToward(Vec3(0f, 1f, 0f)).second, 1e-6f)
        assertEquals(1f, geometry.uvToward(Vec3(0f, -1f, 0f)).second, 1e-6f)
    }

    @Test
    fun everyVertexAgreesWithTheSkyDomeMaths() {
        val geometry = SphereGeometry(latitudeBands = 8, longitudeBands = 16, radius = 2f)

        repeat(geometry.vertexCount()) { index ->
            val (u, v) = geometry.uv(index)
            val angles = SkyDomeMath.equirectangularUvToAzimuthElevation(u, v)
            val expected = SkyDomeMath.azimuthElevationToUnitSphere(angles.azimuth, angles.elevation) * 2f
            val difference = (geometry.position(index) - expected).length()
            assertTrue(difference < 1e-4f, "Vertex $index at u=$u v=$v is $difference away")
        }
    }

    @Test
    fun theSeamOfThePictureClosesExactly() {
        val longitudeBands = 64
        val geometry = SphereGeometry(latitudeBands = 32, longitudeBands = longitudeBands)

        for (lat in 0..32) {
            val first = lat * (longitudeBands + 1)
            val last = first + longitudeBands
            assertEquals(geometry.position(first), geometry.position(last), "Row $lat has a gap")
            assertEquals(0f, geometry.uv(first).first)
            assertEquals(1f, geometry.uv(last).first)
        }
        val behind = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(180f), Degrees.ZERO).toVec3()
        assertTrue((geometry.position(16 * (longitudeBands + 1)) - behind).length() < 1e-5f)
    }

    @Test
    fun theIndicesFitTheVerticesAndTheBuffersWebGlExpects() {
        val geometry = SphereGeometry()

        assertEquals(33 * 65, geometry.vertexCount())
        assertEquals(32 * 64 * 6, geometry.indices.size)
        assertTrue(geometry.indices.all { it >= 0 && it < geometry.vertexCount() })
        assertEquals(20, SphereGeometry.STRIDE_BYTES)
        assertEquals(12, SphereGeometry.TEX_COORD_OFFSET_BYTES)
    }

    private fun SphereGeometry.vertexCount(): Int = vertices.size / SphereGeometry.FLOATS_PER_VERTEX

    private fun SphereGeometry.position(index: Int): Vec3 {
        val offset = index * SphereGeometry.FLOATS_PER_VERTEX
        return Vec3(vertices[offset], vertices[offset + 1], vertices[offset + 2])
    }

    private fun SphereGeometry.uv(index: Int): Pair<Float, Float> {
        val offset = index * SphereGeometry.FLOATS_PER_VERTEX + SphereGeometry.TEX_COORD_OFFSET_FLOATS
        return vertices[offset] to vertices[offset + 1]
    }

    private fun SphereGeometry.uvToward(direction: Vec3): Pair<Float, Float> =
        uv((0 until vertexCount()).maxBy { position(it).dot(direction) })

    private fun assertUv(
        u: Float,
        v: Float,
        actual: Pair<Float, Float>,
    ) {
        assertTrue(abs(actual.first - u) < 1e-5f && abs(actual.second - v) < 1e-5f, "Expected ($u, $v), was $actual")
    }
}
