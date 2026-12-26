package com.dewijones.outdoorar.ar.photo

import com.dewijones.outdoorar.ar.math.PixelSize
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The screen shows only the middle of the camera's picture, cut off so that it covers the screen. The photo is that
// same part in the camera's own pixels, or in fewer when a phone has not the memory for them all.
data class PhotoFrame(
    val left: Int,
    val top: Int,
    val part: PixelSize,
    val size: PixelSize,
) {
    companion object {
        // One full-HD picture. The graphics card holds it several times over, for smooth edges and depth.
        const val MOST_PIXELS = 1_920 * 1_080

        fun of(
            picture: PixelSize,
            screen: PixelSize,
        ): PhotoFrame {
            val perScreenPixel =
                min(picture.width.toDouble() / screen.width, picture.height.toDouble() / screen.height)
            val part =
                PixelSize(
                    width = (screen.width * perScreenPixel).roundToInt().coerceIn(1, picture.width),
                    height = (screen.height * perScreenPixel).roundToInt().coerceIn(1, picture.height),
                )
            val shrink = min(1.0, sqrt(MOST_PIXELS / (part.width.toDouble() * part.height)))
            return PhotoFrame(
                left = (picture.width - part.width) / 2,
                top = (picture.height - part.height) / 2,
                part = part,
                size =
                    PixelSize(
                        width = (part.width * shrink).toInt().coerceAtLeast(1),
                        height = (part.height * shrink).toInt().coerceAtLeast(1),
                    ),
            )
        }
    }
}
