package com.dewijones.outdoorar.ar.sphere

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

internal class SphereMesh(geometry: SphereGeometry = SphereGeometry()) {
    val vertexBuffer: FloatBuffer =
        ByteBuffer.allocateDirect(geometry.vertices.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(geometry.vertices)
    val indexBuffer: ShortBuffer =
        ByteBuffer.allocateDirect(geometry.indices.size * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .put(geometry.indices)
    val indexCount: Int = geometry.indices.size

    init {
        vertexBuffer.position(0)
        indexBuffer.position(0)
    }
}
