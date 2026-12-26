package com.dewijones.outdoorar.ar.match

import com.dewijones.outdoorar.ar.math.PixelSize

class GreyPicture private constructor(
    val size: PixelSize,
    private val levels: FloatArray,
) {
    val half: GreyPicture by lazy { halved() }

    fun level(
        x: Int,
        y: Int,
    ): Double = levels[y * size.width + x].toDouble()

    // Whole numbers are the middles of pixels, so the last place with a pixel on both sides is one short of the edge.
    fun levelBetween(
        x: Double,
        y: Double,
    ): Double {
        if (x < 0.0 || y < 0.0 || x >= size.width - 1 || y >= size.height - 1) return Double.NaN
        val column = x.toInt()
        val row = y.toInt()
        val right = x - column
        val down = y - row
        val top = level(column, row) * (1.0 - right) + level(column + 1, row) * right
        val bottom = level(column, row + 1) * (1.0 - right) + level(column + 1, row + 1) * right
        return top * (1.0 - down) + bottom * down
    }

    private fun halved(): GreyPicture =
        of(PixelSize(size.width / 2, size.height / 2)) { x, y ->
            val sum =
                level(2 * x, 2 * y) + level(2 * x + 1, 2 * y) + level(2 * x, 2 * y + 1) + level(2 * x + 1, 2 * y + 1)
            (sum / 4.0).toFloat()
        }

    companion object {
        const val LONG_SIDE = 160
        private const val SHORTEST_SIDE = 48
        private const val BYTE_MASK = 0xFF

        fun ofBytes(
            width: Int,
            height: Int,
            levels: ByteArray,
        ): GreyPicture? {
            if (width !in SHORTEST_SIDE..LONG_SIDE || height !in SHORTEST_SIDE..LONG_SIDE) return null
            if (levels.size != width * height) return null
            return of(PixelSize(width, height)) { x, y -> (levels[y * width + x].toInt() and BYTE_MASK).toFloat() }
        }

        fun of(
            size: PixelSize,
            levelAt: (x: Int, y: Int) -> Float,
        ): GreyPicture =
            GreyPicture(size, FloatArray(size.width * size.height) { levelAt(it % size.width, it / size.width) })
    }
}
