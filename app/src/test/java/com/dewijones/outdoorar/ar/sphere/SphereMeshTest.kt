package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.Vec3
import org.junit.Assert.assertTrue
import org.junit.Test

class SphereMeshTest {
    @Test
    fun allNonDegenerateTrianglesFaceInwardTowardCameraAtOrigin() {
        val mesh = SphereMesh(latitudeBands = 16, longitudeBands = 32, radius = 1f)
        val vertices = mesh.vertexArray
        val indices = mesh.indexArray

        var checkedTriangles = 0
        var i = 0
        while (i < indices.size) {
            val v0 = vertexPosition(vertices, indices[i].toInt())
            val v1 = vertexPosition(vertices, indices[i + 1].toInt())
            val v2 = vertexPosition(vertices, indices[i + 2].toInt())

            val normal = (v1 - v0).cross(v2 - v0)
            val areaTwice = normal.length()
            if (areaTwice > 1e-6f) {
                val centroid = (v0 + v1 + v2) * (1f / 3f)
                val inwardDirection = -centroid
                val dot = normal.dot(inwardDirection)
                assertTrue(
                    "Triangle starting at index $i faces outward (dot=$dot) and would be backface-culled",
                    dot > 0f,
                )
                checkedTriangles++
            }
            i += 3
        }

        assertTrue("Expected positive count of checked triangles", checkedTriangles > 500)
    }

    private fun vertexPosition(
        vertices: FloatArray,
        vertexIndex: Int,
    ): Vec3 {
        val offset = vertexIndex * SphereMesh.FLOATS_PER_VERTEX
        return Vec3(vertices[offset], vertices[offset + 1], vertices[offset + 2])
    }
}
