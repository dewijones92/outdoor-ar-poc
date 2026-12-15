package com.dewijones.outdoorar.ar.sphere

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class SphereMesh(
    latitudeBands: Int = 32,
    longitudeBands: Int = 64,
    radius: Float = 1f,
) {
    val vertexArray: FloatArray
    val indexArray: ShortArray
    val vertexBuffer: FloatBuffer
    val indexBuffer: ShortBuffer
    val indexCount: Int

    init {
        val vertexCount = (latitudeBands + 1) * (longitudeBands + 1)
        val vertices = FloatArray(vertexCount * FLOATS_PER_VERTEX)
        var vOffset = 0

        for (lat in 0..latitudeBands) {
            val v = lat.toFloat() / latitudeBands
            val elevation = (0.5f - v) * PI.toFloat()
            val cosEl = cos(elevation)
            val sinEl = sin(elevation)

            for (lon in 0..longitudeBands) {
                val u = lon.toFloat() / longitudeBands
                // Match SkyDomeMath: u = 0.5 faces -Z (0 deg azimuth), u = 0.75 faces +X (+90 deg right).
                val azimuth = (u - 0.5f) * (2f * PI.toFloat())
                val x = radius * cosEl * sin(azimuth)
                val y = radius * sinEl
                val z = -radius * cosEl * cos(azimuth)

                vertices[vOffset++] = x
                vertices[vOffset++] = y
                vertices[vOffset++] = z
                vertices[vOffset++] = u
                vertices[vOffset++] = v
            }
        }

        val indices = ShortArray(latitudeBands * longitudeBands * 6)
        var iOffset = 0
        val stride = longitudeBands + 1

        for (lat in 0 until latitudeBands) {
            for (lon in 0 until longitudeBands) {
                val first = (lat * stride + lon).toShort()
                val second = ((lat + 1) * stride + lon).toShort()
                val firstNext = (first + 1).toShort()
                val secondNext = (second + 1).toShort()

                // Inside-facing CCW winding so the camera at the origin sees the inner sky dome under GL_BACK culling.
                indices[iOffset++] = first
                indices[iOffset++] = second
                indices[iOffset++] = firstNext

                indices[iOffset++] = firstNext
                indices[iOffset++] = second
                indices[iOffset++] = secondNext
            }
        }

        vertexArray = vertices
        indexArray = indices
        indexCount = indices.size

        vertexBuffer =
            ByteBuffer.allocateDirect(vertices.size * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(vertices)
        vertexBuffer.position(0)

        indexBuffer =
            ByteBuffer.allocateDirect(indices.size * Short.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .put(indices)
        indexBuffer.position(0)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 5
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
        const val TEX_COORD_OFFSET_BYTES = 3 * Float.SIZE_BYTES
    }
}
