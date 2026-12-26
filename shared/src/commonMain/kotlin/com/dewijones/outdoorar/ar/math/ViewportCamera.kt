package com.dewijones.outdoorar.ar.math

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign

data class ViewportPoint(
    val xPx: Float,
    val yPx: Float,
    val widthPx: Int,
    val heightPx: Int,
)

data class ViewportRays(
    val world: CameraRay,
    val sky: CameraRay,
)

class ViewportCamera(
    projection: FloatArray,
    worldView: FloatArray,
    skyView: FloatArray,
) {
    private val projection = projection.copyOf()
    private val worldView = worldView.copyOf()
    private val skyView = skyView.copyOf()

    init {
        require(projection.size == MATRIX_SIZE && worldView.size == MATRIX_SIZE && skyView.size == MATRIX_SIZE) {
            "ViewportCamera requires 4x4 column-major matrices"
        }
    }

    fun raysThrough(point: ViewportPoint): ViewportRays? {
        val cameraDirection = unproject(point)
        val worldDirection = rotateToWorld(worldView, cameraDirection).toUnitOrNull() ?: return null
        val skyDirection = rotateToWorld(skyView, cameraDirection).toUnitOrNull() ?: return null
        return ViewportRays(
            world = CameraRay(origin = cameraPosition(worldView), direction = worldDirection),
            sky = CameraRay(origin = Vec3.ZERO, direction = skyDirection),
        )
    }

    fun worldMvp(modelMatrix: FloatArray): FloatArray = mvp(worldView, modelMatrix)

    fun skyMvp(modelMatrix: FloatArray): FloatArray = mvp(skyView, modelMatrix)

    fun groundFacing(): Degrees {
        val forward = rotateToWorld(worldView, Vec3(0f, 0f, -1f))
        val ahead =
            if (abs(forward.y) < STEEP_PITCH_SINE) {
                forward
            } else {
                rotateToWorld(worldView, Vec3(0f, 1f, 0f)) * -sign(forward.y)
            }
        return Radians(atan2(ahead.x, -ahead.z)).toDegrees()
    }

    private fun mvp(
        view: FloatArray,
        modelMatrix: FloatArray,
    ): FloatArray = Mat4.multiply(projection, Mat4.multiply(view, modelMatrix))

    private fun unproject(point: ViewportPoint): Vec3 {
        val ndcX = 2f * point.xPx / point.widthPx - 1f
        val ndcY = 1f - 2f * point.yPx / point.heightPx
        return Vec3(
            x = (ndcX + projection[8]) / projection[0],
            y = (ndcY + projection[9]) / projection[5],
            z = -1f,
        )
    }

    private fun cameraPosition(view: FloatArray): Vec3 = -rotateToWorld(view, Vec3(view[12], view[13], view[14]))

    private fun rotateToWorld(
        view: FloatArray,
        v: Vec3,
    ): Vec3 =
        Vec3(
            x = view[0] * v.x + view[1] * v.y + view[2] * v.z,
            y = view[4] * v.x + view[5] * v.y + view[6] * v.z,
            z = view[8] * v.x + view[9] * v.y + view[10] * v.z,
        )

    private companion object {
        const val MATRIX_SIZE = 16
        const val STEEP_PITCH_SINE = 0.95f
    }
}
