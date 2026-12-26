package com.dewijones.outdoorar.ar.walk

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker

data class WalkAlignment(
    val turn: Degrees,
    private val devicePoint: Vec3,
    private val worldPoint: Vec3,
) {
    fun toWorld(device: TrackedPose): TrackedPose =
        device.copy(orientation = toWorld(device.orientation), position = toWorld(device.position))

    fun toWorld(device: DisplayAlignedRotation): DisplayAlignedRotation = RotationMath.applyYawNudge(device, turn)

    fun toWorld(device: Vec3): Vec3 = (device - devicePoint).turnedClockwise(turn) + worldPoint

    fun withGroundAt(deviceHeight: Meters): WalkAlignment =
        copy(
            devicePoint = devicePoint.copy(y = deviceHeight.value),
            worldPoint = worldPoint.copy(y = GROUND.height.value),
        )

    companion object {
        val GROUND = GroundReference.Fixed(Meters.ZERO - SceneRayPicker.CAMERA_HEIGHT_ABOVE_GROUND.toMeters())

        fun pairing(
            device: TrackedPose,
            world: TrackedPose,
        ): WalkAlignment =
            WalkAlignment(
                turn = RotationMath.headingBetween(reference = world.orientation, tracked = device.orientation),
                devicePoint = device.position,
                worldPoint = world.position,
            )
    }
}
