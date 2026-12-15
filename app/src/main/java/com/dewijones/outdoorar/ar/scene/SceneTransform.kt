package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Vec3

data class SceneTransform(
    val heading: Degrees = Degrees.ZERO,
    val shiftX: Meters = Meters.ZERO,
    val shiftZ: Meters = Meters.ZERO,
    val skyTurn: Degrees = Degrees.ZERO,
) {
    fun turnedBy(turn: Degrees): SceneTransform = copy(heading = (heading + turn).normalizedSigned())

    fun shiftedBy(worldOffset: Vec3): SceneTransform =
        copy(
            shiftX = shiftX + Meters(worldOffset.x),
            shiftZ = shiftZ + Meters(worldOffset.z),
        )

    fun headingFor(anchorKind: AnchorKind): Degrees =
        when (anchorKind) {
            AnchorKind.GROUND_6DOF -> heading
            AnchorKind.SKY_DOME_3DOF -> heading + skyTurn
        }

    fun toWorld(
        position: SceneOffsetMeters,
        anchorKind: AnchorKind,
    ): Vec3 = position.toVec3().turnedClockwise(headingFor(anchorKind)) + shiftFor(anchorKind)

    fun toLocal(
        worldPoint: Vec3,
        anchorKind: AnchorKind,
    ): SceneOffsetMeters {
        val local = (worldPoint - shiftFor(anchorKind)).turnedClockwise(-headingFor(anchorKind))
        return SceneOffsetMeters(local.x, local.y, local.z)
    }

    private fun shiftFor(anchorKind: AnchorKind): Vec3 =
        when (anchorKind) {
            AnchorKind.GROUND_6DOF -> Vec3(shiftX.value, 0f, shiftZ.value)
            AnchorKind.SKY_DOME_3DOF -> Vec3.ZERO
        }
}
