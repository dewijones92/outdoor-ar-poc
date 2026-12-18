package com.dewijones.outdoorar.ar.math

import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals

class Mat4Test {
    @Test
    fun perspectiveMatchesTheOpenGlFrustumFormula() {
        val projection =
            Mat4.perspective(
                Degrees(66f),
                aspect = 0.5f,
                near = PositiveMeters.require(0.1f),
                far = PositiveMeters.require(150f),
            )
        val focal = 1f / tan(Degrees(33f).toRadians().value)

        assertEquals(focal / 0.5f, projection[0], 1e-5f)
        assertEquals(focal, projection[5], 1e-5f)
        assertEquals((150f + 0.1f) / (0.1f - 150f), projection[10], 1e-5f)
        assertEquals(-1f, projection[11])
        assertEquals(2f * 150f * 0.1f / (0.1f - 150f), projection[14], 1e-5f)
        assertEquals(0f, projection[15])
    }

    @Test
    fun cameraLensKeepsThePixelSevenFieldOfView() {
        val projection = CameraLens.projection(aspect = 1f)

        assertEquals(1f / tan(Degrees(33f).toRadians().value), projection[5], 1e-5f)
    }

    @Test
    fun turningMatchesTurningAVectorClockwise() {
        val heading = Degrees(35f)
        val model = Mat4.turnScaleTranslate(heading, Vec3(1f, 1f, 1f), Vec3.ZERO)
        val point = Vec3(1.5f, 0.2f, -2f)

        assertClose(point.turnedClockwise(heading), Mat4.transformPoint(model, point))
    }

    @Test
    fun scaleIsAppliedBeforeTheTurnAndTheMove() {
        val model = Mat4.turnScaleTranslate(Degrees(90f), Vec3(2f, 3f, 2f), Vec3(10f, 1f, -4f))

        assertClose(Vec3(10f, 4f, -2f), Mat4.transformPoint(model, Vec3(1f, 1f, 0f)))
    }

    @Test
    fun multiplyComposesRightToLeft() {
        val turn = Mat4.turnScaleTranslate(Degrees(90f), Vec3(1f, 1f, 1f), Vec3.ZERO)
        val move = Mat4.turnScaleTranslate(Degrees.ZERO, Vec3(1f, 1f, 1f), Vec3(0f, 0f, -5f))
        val point = Vec3(1f, 0f, 0f)

        assertClose(
            Mat4.transformPoint(move, Mat4.transformPoint(turn, point)),
            Mat4.transformPoint(Mat4.multiply(move, turn), point),
        )
    }

    private fun assertClose(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals(expected.x, actual.x, 1e-4f, "x of $actual")
        assertEquals(expected.y, actual.y, 1e-4f, "y of $actual")
        assertEquals(expected.z, actual.z, 1e-4f, "z of $actual")
    }
}
