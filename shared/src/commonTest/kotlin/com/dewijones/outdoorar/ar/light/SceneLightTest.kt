package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SceneLightTest {
    @Test
    fun withoutASunTheLightIsSoftAndFromHighUp() {
        val light = SceneLight.NEUTRAL

        assertFalse(light.isSunny)
        assertTrue(light.towardsLight.y > 0.95f)
        assertEquals(1f, greenOnTop(light), 0.06f)
    }

    @Test
    fun aSunBelowTheHorizonGivesTheSameSoftLight() {
        assertEquals(SceneLight.NEUTRAL, light(sunHeight = -1f))
        assertEquals(SceneLight.NEUTRAL, light(sunHeight = -60f))
    }

    @Test
    fun aHighSunGivesTheLightItsOwnDirection() {
        val sun = towards(height = 45f)
        val light = SceneLight.of(sun, LightEstimate.NEUTRAL)

        assertTrue(light.isSunny)
        assertEquals(1f, light.towardsLight.dot(sun), 1e-4f)
        assertTrue(greenOnTop(light) in 0.9f..1.1f, "The ground gets ${greenOnTop(light)}")
    }

    @Test
    fun aLowSunIsWarmerThanAHighOne() {
        val low = light(sunHeight = 11f).sun
        val high = light(sunHeight = 50f).sun

        assertTrue(low.r / low.b > 1.4f * high.r / high.b)
    }

    @Test
    fun aRisingSunNeverMakesTheLightJump() {
        var before = light(sunHeight = -2f)
        for (step in 1..240) {
            val now = light(sunHeight = -2f + step * 0.1f)
            val turned = 1f - before.towardsLight.dot(now.towardsLight)
            assertTrue(turned < 0.01f, "The light turned at step $step by a cosine of $turned")
            assertTrue(abs(now.sun.r - before.sun.r) < 0.03f, "The sun jumped at step $step")
            before = now
        }
    }

    @Test
    fun aShadowIsNeverLongerThanATwelveDegreeSunMakesIt() {
        val height = asin(light(sunHeight = 10.5f).towardsLight.y) * 180f / PI.toFloat()

        assertEquals(12f, height, 0.05f)
    }

    @Test
    fun warmAndDimLightChangeTheObjectsOnlyALittle() {
        val dimAndWarm = SceneLight.of(null, LightEstimate.clamped(brightness = 0f, warmth = 9f))
        val neutral = SceneLight.NEUTRAL

        assertEquals(neutral.sky.g * 0.7f, dimAndWarm.sky.g, 1e-4f)
        assertEquals(neutral.sky.r * 0.7f * 1.1f, dimAndWarm.sky.r, 1e-4f)
        assertEquals(neutral.sky.b * 0.7f * 0.9f, dimAndWarm.sky.b, 1e-4f)
    }

    private fun light(sunHeight: Float) = SceneLight.of(towards(sunHeight), LightEstimate.NEUTRAL)

    private fun towards(height: Float): UnitVec3 {
        val radians = Degrees(height).toRadians().value
        return UnitVec3.require(Vec3(cos(radians) * 0.6f, sin(radians), -cos(radians) * 0.8f))
    }

    private fun greenOnTop(light: SceneLight): Float = light.sky.g + light.sun.g * light.towardsLight.y
}
