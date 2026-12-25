package com.dewijones.outdoorar.ar.math

import kotlin.jvm.JvmInline
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.tan

data class PixelSize(
    val width: Int,
    val height: Int,
) {
    init {
        require(width > 0 && height > 0) { "PixelSize must be positive, got ${width}x$height" }
    }

    companion object {
        fun ofOrNull(
            width: Int,
            height: Int,
        ): PixelSize? = if (width > 0 && height > 0) PixelSize(width, height) else null
    }
}

@JvmInline
value class LongSideFov private constructor(val angle: Degrees) {
    companion object {
        private val NARROWEST = Degrees(40f)
        private val WIDEST = Degrees(100f)

        val PIXEL_7 = LongSideFov(CameraLens.VERTICAL_FOV)

        fun ofOrNull(angle: Degrees): LongSideFov? =
            if (angle.value.isFinite() && angle >= NARROWEST && angle <= WIDEST) LongSideFov(angle) else null
    }
}

object PictureLens {
    fun projection(
        fov: LongSideFov,
        picture: PixelSize?,
        viewport: PixelSize,
    ): FloatArray {
        val focal = focalPx(fov.angle, picture, viewport)
        return Mat4.perspective(
            verticalFov = Radians(2f * atan(viewport.height / (2f * focal))).toDegrees(),
            aspect = viewport.width.toFloat() / viewport.height,
            near = CameraLens.NEAR_CLIP,
            far = CameraLens.FAR_CLIP,
        )
    }

    // Cover scales the picture by the larger side ratio and crops the rest. Scaling a picture scales its focal length
    // with it, and cropping leaves the focal length alone.
    fun focalPx(
        longSideAngle: Degrees,
        picture: PixelSize?,
        viewport: PixelSize,
    ): Float {
        val shown = picture ?: viewport
        val coverScale =
            max(viewport.width.toFloat() / shown.width, viewport.height.toFloat() / shown.height)
        val longSide = max(shown.width, shown.height) * coverScale
        return longSide / (2f * tan(longSideAngle.toRadians().value / 2f))
    }
}
