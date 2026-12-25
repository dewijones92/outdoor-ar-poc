package com.dewijones.outdoorar.ar.sphere

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SphereGeometry(
    latitudeBands: Int = 32,
    longitudeBands: Int = 64,
    radius: Float = 1f,
) {
    val vertices = FloatArray((latitudeBands + 1) * (longitudeBands + 1) * FLOATS_PER_VERTEX)
    val indices = ShortArray(latitudeBands * longitudeBands * INDICES_PER_CELL)

    init {
        var vOffset = 0
        for (lat in 0..latitudeBands) {
            val v = lat.toFloat() / latitudeBands
            val elevation = (0.5f - v) * PI.toFloat()
            val cosEl = cos(elevation)
            val sinEl = sin(elevation)

            for (lon in 0..longitudeBands) {
                val u = lon.toFloat() / longitudeBands
                // Match SkyDomeMath: u = 0.5 faces -Z (0 deg azimuth), u = 0.75 faces +X (+90 deg right).
                // The last column repeats the first column's angle, so the texture seam closes without a gap.
                val azimuth = ((lon % longitudeBands).toFloat() / longitudeBands - 0.5f) * (2f * PI.toFloat())

                vertices[vOffset++] = radius * cosEl * sin(azimuth)
                vertices[vOffset++] = radius * sinEl
                vertices[vOffset++] = -radius * cosEl * cos(azimuth)
                vertices[vOffset++] = u
                vertices[vOffset++] = v
            }
        }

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
    }

    companion object {
        const val FLOATS_PER_VERTEX = 5
        const val TEX_COORD_OFFSET_FLOATS = 3
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * Float.SIZE_BYTES
        const val TEX_COORD_OFFSET_BYTES = TEX_COORD_OFFSET_FLOATS * Float.SIZE_BYTES
        private const val INDICES_PER_CELL = 6
    }
}
