package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.CameraLens
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.sin

class AssetPicture(
    val modelMatrix: FloatArray,
    val mvpMatrix: FloatArray,
) {
    companion object {
        private val FIELD_OF_VIEW = Degrees(30f)
        private val LOOKING_DOWN = Degrees(-18f)
        private val FROM_THE_SIDE = Degrees(-35f)
        private val FULL_SIZE = Vec3(1f, 1f, 1f)

        fun of(mesh: MeshData): AssetPicture {
            val distance = mesh.boundingRadius / sin(FIELD_OF_VIEW.toRadians().value / 2f)
            val orientation = SensorTraceCodec.yawPitchToAlignedRotation(FROM_THE_SIDE, LOOKING_DOWN)
            val towardsObject = orientation.quaternion.rotate(UnitVec3.FORWARD_NEG_Z)
            val camera = Vec3(0f, mesh.boundingCenterY, 0f) - towardsObject * distance
            val model = Mat4.turnScaleTranslate(Degrees.ZERO, FULL_SIZE, Vec3.ZERO)
            val view =
                Mat4.multiply(
                    RotationMath.toOpenGlViewMatrix(orientation),
                    Mat4.turnScaleTranslate(Degrees.ZERO, FULL_SIZE, -camera),
                )
            val projection =
                Mat4.perspective(FIELD_OF_VIEW, aspect = 1f, near = CameraLens.NEAR_CLIP, far = CameraLens.FAR_CLIP)
            return AssetPicture(modelMatrix = model, mvpMatrix = Mat4.multiply(projection, view))
        }
    }
}
