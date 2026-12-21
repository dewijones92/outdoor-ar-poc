package com.dewijones.outdoorar.ar.text

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale
import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FixedDecimalJvmParityTest {
    @Test
    fun matchesStringFormatForRandomFloatsAndDoubles() {
        val random = Random(SEED)
        repeat(SAMPLES) {
            val magnitude = 10.0.pow(random.nextInt(-8, 9))
            val value = (random.nextDouble() * 2.0 - 1.0) * magnitude
            val decimals = random.nextInt(0, 8)
            assertMatchesJava(value, decimals)
            assertMatchesJava(value.toFloat(), decimals)
        }
    }

    @Test
    fun matchesStringFormatOnTiesAndEdges() {
        val doubles =
            listOf(
                0.0, -0.0, 0.5, 1.5, 2.5, -2.5, 0.125, -0.125, 0.15, 0.25, 0.35, 0.615, 1.005, 2.675,
                999.9996, 9.9999995, 1e-7, 1e21, 6.371e6, 51.8819, -4.0108, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, Double.MAX_VALUE,
            )
        val floats =
            listOf(
                0f, -0f, 0.1f, 0.7f, 1f / 3f, 0.5f, 2.5f, -2.5f, 33.33f, 1e-5f, 123.456f, -123.456f,
                359.9999f, Float.NaN, Float.MIN_VALUE, Float.MAX_VALUE,
            )
        for (decimals in 0..7) {
            doubles.forEach { assertMatchesJava(it, decimals) }
            floats.forEach { assertMatchesJava(it, decimals) }
        }
    }

    private fun assertMatchesJava(
        value: Double,
        decimals: Int,
    ) {
        assertEquals(
            String.format(Locale.US, "%.${decimals}f", value),
            FixedDecimal.format(value, decimals),
            "double $value with $decimals decimals",
        )
    }

    private fun assertMatchesJava(
        value: Float,
        decimals: Int,
    ) {
        val expected =
            if (value.isFinite() && value != 0f) {
                String.format(Locale.US, "%.${decimals}f", BigDecimal(value.toString()))
            } else {
                String.format(Locale.US, "%.${decimals}f", value)
            }
        assertEquals(expected, FixedDecimal.format(value, decimals), "float $value with $decimals decimals")
    }

    @Test
    fun ordinaryFloatsDifferFromStringFormatOnlyOnTiesInTheirShortestForm() {
        val random = Random(SEED)
        var changed = 0
        repeat(SAMPLES) {
            val value = ((random.nextDouble() * 2.0 - 1.0) * 100.0).toFloat()
            val decimals = random.nextInt(0, 5)
            val ours = FixedDecimal.format(value, decimals)
            val java = String.format(Locale.US, "%.${decimals}f", value)
            if (ours != java) {
                changed++
                val shortest = BigDecimal(value.toString()).abs().stripTrailingZeros()
                val isTie =
                    shortest.scale() == decimals + 1 &&
                        shortest.unscaledValue().mod(BigInteger.TEN) == BigInteger.valueOf(TIE_DIGIT)
                assertTrue(isTie, "float $value with $decimals decimals: $ours here, $java from String.format")
            }
        }
        println("Floats that now differ from String.format, all ties in their shortest form: $changed of $SAMPLES")
        assertEquals("1.1", String.format(Locale.US, "%.1f", 1.15f))
        assertEquals("1.2", FixedDecimal.format(1.15f, 1))
    }

    @Test
    fun aRuntimeFloatIsRoundedTo32BitsBeforeItsDigitsAreTaken() {
        val nearATie = "1149.99997".toDouble().toFloat()

        assertEquals(1150f, nearATie)
        assertEquals("1.2 km", ScenePlacementText.distance(Meters(nearATie)))
    }

    private companion object {
        const val SEED = 20_261_218
        const val SAMPLES = 50_000
        const val TIE_DIGIT = 5L
    }
}
