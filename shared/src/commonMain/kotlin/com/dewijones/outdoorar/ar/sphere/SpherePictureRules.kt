package com.dewijones.outdoorar.ar.sphere

import com.dewijones.outdoorar.ar.math.PixelSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class SpherePictureShape {
    TWICE_AS_WIDE,
    NEARLY_TWICE_AS_WIDE,
}

data class FittedSpherePicture(
    val size: PixelSize,
    val shape: SpherePictureShape,
)

sealed interface SpherePictureVerdict {
    data class Usable(val picture: FittedSpherePicture) : SpherePictureVerdict

    data class Refused(val problem: SpherePictureProblem) : SpherePictureVerdict
}

object SpherePictureRules {
    const val MAX_TEXTURE_SIDE = 4096
    const val MAX_FILE_BYTES = 80_000_000.0
    private const val MAX_PIXELS = 8_192.0 * 4_096.0
    private const val WIDTH_OVER_HEIGHT = 2.0
    private const val UNNOTICED_MISMATCH = 0.01
    private const val LARGEST_MISMATCH = 0.05

    fun fileProblem(bytes: Double): SpherePictureProblem? =
        SpherePictureProblem.TooBig.takeIf { bytes > MAX_FILE_BYTES }

    fun judge(
        size: PixelSize?,
        deviceMaxSide: Int,
    ): SpherePictureVerdict {
        if (size == null) return SpherePictureVerdict.Refused(SpherePictureProblem.Unreadable)
        val mismatch = abs(size.width.toDouble() / size.height / WIDTH_OVER_HEIGHT - 1.0)
        return when {
            mismatch > LARGEST_MISMATCH -> SpherePictureVerdict.Refused(SpherePictureProblem.WrongShape(size))
            size.width.toDouble() * size.height > MAX_PIXELS ->
                SpherePictureVerdict.Refused(SpherePictureProblem.TooBig)
            else ->
                SpherePictureVerdict.Usable(
                    FittedSpherePicture(
                        size = fitted(size, deviceMaxSide),
                        shape =
                            if (mismatch > UNNOTICED_MISMATCH) {
                                SpherePictureShape.NEARLY_TWICE_AS_WIDE
                            } else {
                                SpherePictureShape.TWICE_AS_WIDE
                            },
                    ),
                )
        }
    }

    fun fitted(
        size: PixelSize,
        deviceMaxSide: Int,
    ): PixelSize {
        val limit = min(MAX_TEXTURE_SIDE, deviceMaxSide.coerceAtLeast(1))
        val longest = max(size.width, size.height)
        if (longest <= limit) return size
        val scale = limit.toDouble() / longest
        return PixelSize(
            width = (size.width * scale).roundToInt().coerceAtLeast(1),
            height = (size.height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}
