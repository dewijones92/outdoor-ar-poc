package com.dewijones.outdoorar.ar.math

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object Mat4 {
    const val SIZE = 16

    fun perspective(
        verticalFov: Degrees,
        aspect: Float,
        near: PositiveMeters,
        far: PositiveMeters,
    ): FloatArray {
        val focal = 1f / tan(verticalFov.toRadians().value / 2f)
        val rangeReciprocal = 1f / (near.value - far.value)
        return FloatArray(SIZE).apply {
            this[0] = focal / aspect
            this[5] = focal
            this[10] = (far.value + near.value) * rangeReciprocal
            this[11] = -1f
            this[14] = 2f * far.value * near.value * rangeReciprocal
        }
    }

    fun turnScaleTranslate(
        turnClockwise: Degrees,
        scale: Vec3,
        translation: Vec3,
    ): FloatArray {
        val angle = (-turnClockwise).toRadians().value
        val c = cos(angle)
        val s = sin(angle)
        return floatArrayOf(
            c * scale.x,
            0f,
            -s * scale.x,
            0f,
            0f,
            scale.y,
            0f,
            0f,
            s * scale.z,
            0f,
            c * scale.z,
            0f,
            translation.x,
            translation.y,
            translation.z,
            1f,
        )
    }

    fun multiply(
        left: FloatArray,
        right: FloatArray,
    ): FloatArray {
        require(left.size == SIZE && right.size == SIZE) { "Mat4.multiply requires 4x4 column-major matrices" }
        return FloatArray(SIZE) { index ->
            val column = index / 4
            val row = index % 4
            (0 until 4).fold(0f) { sum, k -> sum + left[k * 4 + row] * right[column * 4 + k] }
        }
    }

    fun transformPoint(
        matrix: FloatArray,
        point: Vec3,
    ): Vec3 {
        require(matrix.size == SIZE) { "Mat4.transformPoint requires a 4x4 column-major matrix" }
        return Vec3(
            x = matrix[0] * point.x + matrix[4] * point.y + matrix[8] * point.z + matrix[12],
            y = matrix[1] * point.x + matrix[5] * point.y + matrix[9] * point.z + matrix[13],
            z = matrix[2] * point.x + matrix[6] * point.y + matrix[10] * point.z + matrix[14],
        )
    }
}

object CameraLens {
    // Matches Pixel 7 rear main camera vertical FOV (~66 deg in portrait).
    val VERTICAL_FOV = Degrees(66f)
    val NEAR_CLIP = PositiveMeters.require(0.1f)
    val FAR_CLIP = PositiveMeters.require(150f)

    fun projection(aspect: Float): FloatArray = Mat4.perspective(VERTICAL_FOV, aspect, NEAR_CLIP, FAR_CLIP)
}
