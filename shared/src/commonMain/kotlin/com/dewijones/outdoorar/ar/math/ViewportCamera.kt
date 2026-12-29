package com.dewijones.outdoorar.ar.math

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.sign

data class ProjectedPoint(
    val ndcX: Float,
    val ndcY: Float,
    val isInFront: Boolean,
) {
    val isInView: Boolean
        get() = isInFront && abs(ndcX) <= 1f && abs(ndcY) <= 1f
}

data class HalfFov(
    val horizontal: Radians,
    val vertical: Radians,
)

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

    fun worldToCamera(worldPoint: Vec3): Vec3 = Mat4.transformPoint(worldView, worldPoint)

    fun skyToCamera(skyPoint: Vec3): Vec3 = Mat4.transformPoint(skyView, skyPoint)

    fun projectCameraPoint(cameraPoint: Vec3): ProjectedPoint {
        val clipX =
            projection[0] * cameraPoint.x +
                projection[4] * cameraPoint.y +
                projection[8] * cameraPoint.z +
                projection[12]
        val clipY =
            projection[1] * cameraPoint.x +
                projection[5] * cameraPoint.y +
                projection[9] * cameraPoint.z +
                projection[13]
        val clipW =
            projection[3] * cameraPoint.x +
                projection[7] * cameraPoint.y +
                projection[11] * cameraPoint.z +
                projection[15]
        return if (clipW > CLIP_W_EPSILON) {
            ProjectedPoint(ndcX = clipX / clipW, ndcY = clipY / clipW, isInFront = true)
        } else {
            ProjectedPoint(ndcX = 0f, ndcY = 0f, isInFront = false)
        }
    }

    fun halfFov(): HalfFov {
        val horizontal = if (abs(projection[0]) > FOV_EPSILON) atan(1f / abs(projection[0])) else DEFAULT_HALF_FOV_RAD
        val vertical = if (abs(projection[5]) > FOV_EPSILON) atan(1f / abs(projection[5])) else DEFAULT_HALF_FOV_RAD
        return HalfFov(horizontal = Radians(horizontal), vertical = Radians(vertical))
    }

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
        const val CLIP_W_EPSILON = 1e-4f
        const val FOV_EPSILON = 1e-4f
        const val DEFAULT_HALF_FOV_RAD = 0.52f
    }
}
