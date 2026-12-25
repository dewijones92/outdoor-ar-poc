package com.dewijones.outdoorar.ar.sphere

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteOrder

class SphereMeshTest {
    @Test
    fun theBuffersHoldTheWholeSharedGeometryReadyForOpenGl() {
        val geometry = SphereGeometry()
        val mesh = SphereMesh(geometry)

        assertTrue(mesh.vertexBuffer.isDirect && mesh.indexBuffer.isDirect)
        assertEquals(ByteOrder.nativeOrder(), mesh.vertexBuffer.order())
        assertEquals(ByteOrder.nativeOrder(), mesh.indexBuffer.order())
        assertEquals(0, mesh.vertexBuffer.position())
        assertEquals(0, mesh.indexBuffer.position())

        val vertices = FloatArray(mesh.vertexBuffer.remaining()).also { mesh.vertexBuffer.get(it) }
        val indices = ShortArray(mesh.indexBuffer.remaining()).also { mesh.indexBuffer.get(it) }
        assertArrayEquals(geometry.vertices, vertices, 0f)
        assertArrayEquals(geometry.indices, indices)
        assertEquals(indices.size, mesh.indexCount)
    }
}
