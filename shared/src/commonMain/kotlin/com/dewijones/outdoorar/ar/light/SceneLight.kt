package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class SceneLight(
    val towardsLight: UnitVec3,
    val sun: LinearColor,
    val sky: LinearColor,
    val ground: LinearColor,
    val sunshine: Float,
) {
    val isSunny: Boolean
        get() = sunshine > 0.5f

    val shadowDarkness: Float
        get() = SOFT_SHADOW + (SUN_SHADOW - SOFT_SHADOW) * sunshine

    companion object {
        private val SOFT_DIRECTION = UnitVec3.require(Vec3(0.21f, 1f, 0.16f))
        private val SOFT =
            SceneLight(
                towardsLight = SOFT_DIRECTION,
                sun = LinearColor(0.50f, 0.50f, 0.49f),
                sky = LinearColor(0.50f, 0.52f, 0.55f),
                ground = LinearColor(0.30f, 0.29f, 0.28f),
                sunshine = 0f,
            )
        private val SUNNY_SKY = LinearColor(0.36f, 0.40f, 0.46f)
        private val SUNNY_GROUND = LinearColor(0.24f, 0.23f, 0.21f)
        private val HIGH_SUN = LinearColor(0.86f, 0.82f, 0.76f)
        private val LOW_SUN = LinearColor(0.84f, 0.62f, 0.40f)
        private val LOWEST_SHADOW = Degrees(12f)
        private const val FULL_SUNSHINE_HEIGHT = 0.17f
        private const val WARM_UNTIL_HEIGHT = 0.5f
        private const val WARMTH_TINT = 0.1f
        private const val SOFT_SHADOW = 0.24f
        private const val SUN_SHADOW = 0.42f

        val NEUTRAL = of(towardsSun = null, estimate = LightEstimate.NEUTRAL)
        val PICTURE =
            of(towardsSun = UnitVec3.require(Vec3(0.45f, 0.85f, 0.35f)), estimate = LightEstimate.NEUTRAL)

        fun of(
            towardsSun: UnitVec3?,
            estimate: LightEstimate,
        ): SceneLight {
            val tint =
                LinearColor(
                    r = 1f + WARMTH_TINT * estimate.warmth,
                    g = 1f,
                    b = 1f - WARMTH_TINT * estimate.warmth,
                ) * estimate.brightness
            val light = if (towardsSun == null) SOFT else underSun(towardsSun)
            return light.copy(sun = light.sun * tint, sky = light.sky * tint, ground = light.ground * tint)
        }

        private fun underSun(towardsSun: UnitVec3): SceneLight {
            val sunshine = smoothly(towardsSun.y / FULL_SUNSHINE_HEIGHT)
            if (sunshine <= 0f) return SOFT
            val raised = raised(towardsSun)
            val direction = SOFT_DIRECTION.toVec3().lerp(raised, sunshine)
            val sunColour = LOW_SUN.lerp(HIGH_SUN, smoothly(towardsSun.y / WARM_UNTIL_HEIGHT))
            return SceneLight(
                towardsLight = UnitVec3.require(direction),
                sun = SOFT.sun.lerp(sunColour, sunshine),
                sky = SOFT.sky.lerp(SUNNY_SKY, sunshine),
                ground = SOFT.ground.lerp(SUNNY_GROUND, sunshine),
                sunshine = sunshine,
            )
        }

        private fun raised(towardsSun: UnitVec3): Vec3 {
            val lowest = LOWEST_SHADOW.toRadians().value
            if (towardsSun.y >= sin(lowest)) return towardsSun.toVec3()
            val across = max(hypot(towardsSun.x, towardsSun.z), 1e-6f)
            val stretch = cos(lowest) / across
            return Vec3(towardsSun.x * stretch, sin(lowest), towardsSun.z * stretch)
        }

        private fun smoothly(value: Float): Float {
            val t = value.coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
