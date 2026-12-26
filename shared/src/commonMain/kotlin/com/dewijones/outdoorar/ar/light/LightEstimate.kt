package com.dewijones.outdoorar.ar.light

import kotlin.math.log2
import kotlin.math.pow

data class LinearColor(
    val r: Float,
    val g: Float,
    val b: Float,
) {
    operator fun plus(other: LinearColor): LinearColor = LinearColor(r + other.r, g + other.g, b + other.b)

    operator fun times(scalar: Float): LinearColor = LinearColor(r * scalar, g * scalar, b * scalar)

    operator fun times(other: LinearColor): LinearColor = LinearColor(r * other.r, g * other.g, b * other.b)

    fun lerp(
        target: LinearColor,
        fraction: Float,
    ): LinearColor = this * (1f - fraction) + target * fraction

    fun toFloatArray(): FloatArray = floatArrayOf(r, g, b)
}

@ConsistentCopyVisibility
data class LightEstimate private constructor(
    val brightness: Float,
    val warmth: Float,
) {
    fun lerp(
        target: LightEstimate,
        fraction: Float,
    ): LightEstimate =
        LightEstimate(
            brightness = brightness + (target.brightness - brightness) * fraction,
            warmth = warmth + (target.warmth - warmth) * fraction,
        )

    companion object {
        val NEUTRAL = LightEstimate(brightness = 1f, warmth = 0f)
        val BRIGHTNESS = 0.7f..1.1f
        val WARMTH = -1f..1f

        fun clamped(
            brightness: Float,
            warmth: Float,
        ): LightEstimate =
            LightEstimate(
                brightness = if (brightness.isFinite()) brightness.coerceIn(BRIGHTNESS) else NEUTRAL.brightness,
                warmth = if (warmth.isFinite()) warmth.coerceIn(WARMTH) else NEUTRAL.warmth,
            )
    }
}

// A phone camera keeps its picture near a middle grey by itself, so a dark or a bright picture says less about the
// light than it seems. That is why both numbers move the objects only a little. The colour of the light is read from
// things in the picture that are nearly grey, because grass or a blue sky would otherwise pass for green or blue light.
object PictureLight {
    private const val BYTES_PER_PIXEL = 4
    private const val PIXELS_PER_SAMPLE = 5
    private const val USUAL_LEVEL = 0.42f
    private const val BRIGHTNESS_POWER = 0.6f
    private const val MOST_COLOUR = 0.3f
    private const val DARKEST_GREY = 50
    private const val LIGHTEST_GREY = 250
    private const val SMALLEST_GREY_SHARE = 0.05f
    private const val SRGB_POWER = 2.2f

    fun estimate(colours: ByteArray): LightEstimate? {
        var samples = 0
        var greys = 0
        var level = 0f
        var red = 0f
        var blue = 0f
        for (at in 0..colours.size - BYTES_PER_PIXEL step BYTES_PER_PIXEL * PIXELS_PER_SAMPLE) {
            val r = colours[at].toInt() and 0xFF
            val g = colours[at + 1].toInt() and 0xFF
            val b = colours[at + 2].toInt() and 0xFF
            samples++
            level += 0.299f * r + 0.587f * g + 0.114f * b
            if (!isNearlyGrey(r, g, b)) continue
            greys++
            red += r
            blue += b
        }
        if (samples == 0) return null
        val hasGrey = greys >= samples * SMALLEST_GREY_SHARE
        return LightEstimate.clamped(
            brightness = (level / samples / 255f / USUAL_LEVEL).pow(BRIGHTNESS_POWER),
            warmth = if (hasGrey) LightWarmth.of((red / blue).pow(SRGB_POWER)) else LightEstimate.NEUTRAL.warmth,
        )
    }

    private fun isNearlyGrey(
        r: Int,
        g: Int,
        b: Int,
    ): Boolean {
        val most = maxOf(r, g, b)
        return most in DARKEST_GREY..LIGHTEST_GREY && most - minOf(r, g, b) <= most * MOST_COLOUR
    }
}

// WebXR gives the light from all around as spherical harmonics and the strongest light on its own. A white surface
// sends back 0.282 of the first harmonic, and 1 / pi of a light that it faces. It rarely faces it, so half of that is
// counted.
object PhoneLight {
    private const val AROUND_SHARE = 0.282f
    private const val STRONGEST_SHARE = 0.16f
    private const val USUAL_LEVEL = 0.45f
    private const val BRIGHTNESS_POWER = 0.5f

    fun estimate(
        around: LinearColor,
        strongest: LinearColor,
    ): LightEstimate? {
        val light = around * AROUND_SHARE + strongest * STRONGEST_SHARE
        val level = 0.2126f * light.r + 0.7152f * light.g + 0.0722f * light.b
        if (!level.isFinite() || level <= 0f || light.r <= 0f || light.b <= 0f) return null
        return LightEstimate.clamped(
            brightness = (level / USUAL_LEVEL).pow(BRIGHTNESS_POWER),
            warmth = LightWarmth.of(light.r / light.b),
        )
    }
}

private object LightWarmth {
    private const val DOUBLINGS_FOR_WARMEST = 0.9f

    fun of(redOverBlue: Float): Float = log2(redOverBlue) / DOUBLINGS_FOR_WARMEST
}
