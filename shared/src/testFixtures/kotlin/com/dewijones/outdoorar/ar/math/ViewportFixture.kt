package com.dewijones.outdoorar.ar.math

import kotlin.math.tan

object ViewportFixture {
    const val WIDTH_PX = 1080
    const val HEIGHT_PX = 2400

    private const val NEAR = 0.1f
    private const val FAR = 20f

    fun touch(
        xPx: Float,
        yPx: Float,
    ): ViewportPoint = ViewportPoint(xPx = xPx, yPx = yPx, widthPx = WIDTH_PX, heightPx = HEIGHT_PX)

    fun orientation(
        yaw: Degrees = Degrees.ZERO,
        pitch: Degrees = Degrees.ZERO,
    ): DisplayAlignedRotation =
        DisplayAlignedRotation(
            UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_Y, (-yaw).toRadians()) *
                UnitQuaternion.fromAxisAngle(UnitVec3.UNIT_X, pitch.toRadians()),
        )

    fun projection(
        offCentreX: Float = 0f,
        offCentreY: Float = 0f,
    ): FloatArray {
        val focal = 1f / tan(Degrees(33f).toRadians().value)
        val aspect = WIDTH_PX.toFloat() / HEIGHT_PX
        return FloatArray(16).apply {
            this[0] = focal / aspect
            this[5] = focal
            this[8] = offCentreX
            this[9] = offCentreY
            this[10] = (FAR + NEAR) / (NEAR - FAR)
            this[11] = -1f
            this[14] = 2f * FAR * NEAR / (NEAR - FAR)
        }
    }

    fun view(
        orientation: DisplayAlignedRotation,
        position: Vec3 = Vec3.ZERO,
    ): FloatArray {
        val view = RotationMath.toOpenGlViewMatrix(orientation)
        val translated = transform(view, floatArrayOf(-position.x, -position.y, -position.z, 1f))
        view[12] = translated[0]
        view[13] = translated[1]
        view[14] = translated[2]
        return view
    }

    fun project(
        projection: FloatArray,
        view: FloatArray,
        worldPoint: Vec3,
    ): ViewportPoint {
        val eye = transform(view, floatArrayOf(worldPoint.x, worldPoint.y, worldPoint.z, 1f))
        val clip = transform(projection, eye)
        require(clip[3] > 0f) { "World point $worldPoint is behind the camera" }
        return touch(
            xPx = (clip[0] / clip[3] + 1f) * 0.5f * WIDTH_PX,
            yPx = (1f - clip[1] / clip[3]) * 0.5f * HEIGHT_PX,
        )
    }

    private fun transform(
        matrix: FloatArray,
        vector: FloatArray,
    ): FloatArray =
        FloatArray(4) { row ->
            (0 until 4).map { column -> matrix[column * 4 + row] * vector[column] }.sum()
        }
}

class TestViewport(
    val position: Vec3 = Vec3.ZERO,
    val orientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    private val projection: FloatArray = ViewportFixture.projection(),
) {
    private val worldView = ViewportFixture.view(orientation, position)
    private val skyView = ViewportFixture.view(orientation)
    private val camera = ViewportCamera(projection = projection, worldView = worldView, skyView = skyView)

    fun raysAt(
        xPx: Float,
        yPx: Float,
    ): ViewportRays = raysAt(ViewportFixture.touch(xPx, yPx))

    fun raysAt(point: ViewportPoint): ViewportRays = requireNotNull(camera.raysThrough(point))

    fun projectWorld(worldPoint: Vec3): ViewportPoint = ViewportFixture.project(projection, worldView, worldPoint)

    fun projectSky(skyPoint: Vec3): ViewportPoint = ViewportFixture.project(projection, skyView, skyPoint)
}
