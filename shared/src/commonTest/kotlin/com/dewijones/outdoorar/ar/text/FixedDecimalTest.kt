package com.dewijones.outdoorar.ar.text

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import kotlin.test.Test
import kotlin.test.assertEquals

class FixedDecimalTest {
    @Test
    fun zeroKeepsItsSignAndPadsTheDecimals() {
        assertEquals("0.000", FixedDecimal.format(0f, 3))
        assertEquals("-0.000", FixedDecimal.format(-0f, 3))
        assertEquals("0", FixedDecimal.format(0.0, 0))
        assertEquals("-0.0", FixedDecimal.format(-0.01, 1))
    }

    @Test
    fun tiesRoundHalfUpAwayFromZero() {
        assertEquals("0.13", FixedDecimal.format(0.125, 2))
        assertEquals("-0.13", FixedDecimal.format(-0.125, 2))
        assertEquals("1", FixedDecimal.format(0.5f, 0))
        assertEquals("3", FixedDecimal.format(2.5, 0))
        assertEquals("-3", FixedDecimal.format(-2.5f, 0))
        assertEquals("0.2", FixedDecimal.format(0.15, 1))
        assertEquals("1.01", FixedDecimal.format(1.005, 2))
    }

    @Test
    fun roundingCarriesIntoTheWholePart() {
        assertEquals("1000.000", FixedDecimal.format(999.9996, 3))
        assertEquals("-10.0", FixedDecimal.format(-9.96, 1))
        assertEquals("0.00001", FixedDecimal.format(0.00001f, 5))
    }

    @Test
    fun negativesLargeValuesAndCoordinatesMatchJavaFixedPoint() {
        assertEquals("-123.456", FixedDecimal.format(-123.456f, 3))
        assertEquals("-3.7654321", FixedDecimal.format(-3.7654321, 7))
        assertEquals("52.1234567", FixedDecimal.format(52.1234567, 7))
        assertEquals("12345678.9", FixedDecimal.format(12345678.9, 1))
        assertEquals("1000000000000000000000", FixedDecimal.format(1e21, 0))
        assertEquals("0.00000", FixedDecimal.format(1e-7, 5))
    }

    @Test
    fun nonFiniteValuesUseJavaSpelling() {
        assertEquals("NaN", FixedDecimal.format(Float.NaN, 1))
        assertEquals("Infinity", FixedDecimal.format(Double.POSITIVE_INFINITY, 2))
        assertEquals("-Infinity", FixedDecimal.format(Float.NEGATIVE_INFINITY, 2))
    }

    @Test
    fun distanceTextIsUnchanged() {
        assertEquals("1.2 km", ScenePlacementText.distance(Meters(1234f)))
        assertEquals("1000 m", ScenePlacementText.distance(Meters(999.5f)))
        assertEquals("0 m", ScenePlacementText.distance(Meters(0.4f)))
        assertEquals("37 m", ScenePlacementText.distance(Meters(36.5f)))
    }

    @Test
    fun floatsRoundFromTheirShortestDigitsSoTheJvmAndJsAgree() {
        assertEquals("1.2 km", ScenePlacementText.distance(Meters(1150f)))
        assertEquals("2.4 km", ScenePlacementText.distance(Meters(2350f)))
        assertEquals("1.0 km", ScenePlacementText.distance(Meters(1049f)))
        assertEquals("0.2", FixedDecimal.format(0.15f, 1))
        assertEquals("1.2", FixedDecimal.format(1.15f, 1))
        assertEquals("2.68", FixedDecimal.format(2.675f, 2))
        assertEquals("-0.35", FixedDecimal.format(-0.345f, 2))
        assertEquals("0.100", FixedDecimal.format(0.1f, 3))
        assertEquals("1.2346", FixedDecimal.format(1.23456f, 4))
    }
}
