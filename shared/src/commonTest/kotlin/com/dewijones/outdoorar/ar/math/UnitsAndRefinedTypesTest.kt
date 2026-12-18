package com.dewijones.outdoorar.ar.math

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnitsAndRefinedTypesTest {
    @Test
    fun degreesAndRadiansConvertRoundTripAndNormalizeSignedRange() {
        val deg = Degrees(90f)
        assertEquals((PI / 2.0).toFloat(), deg.toRadians().value, 1e-5f)
        assertEquals(90f, deg.toRadians().toDegrees().value, 1e-4f)

        assertEquals(180f, Degrees(-180f).normalizedSigned().value, 1e-4f)
        assertEquals(-60f, Degrees(300f).normalizedSigned().value, 1e-4f)
        assertEquals(90f, Degrees(-270f).normalizedSigned().value, 1e-4f)
    }

    @Test
    fun preciseAnglesKeepDoublePrecisionForGeographicMaths() {
        val tinyLatitudeStep = PreciseDegrees(51.88190001) - PreciseDegrees(51.8819)

        assertEquals(1e-8 * PI / 180.0, tinyLatitudeStep.toRadians().value, 1e-15)
        assertEquals(PI / 2.0, PreciseDegrees(90.0).toRadians().value, 1e-15)
        assertEquals(180.0, PreciseRadians(PI).toDegrees().value, 1e-12)
        assertEquals(45.0, ((PreciseDegrees(30.0) + PreciseDegrees(60.0)) / 2.0).value, 1e-12)
        assertEquals(Degrees(12.5f), PreciseDegrees(12.5).toFloatDegrees())
    }

    @Test
    fun positiveMetersRejectsNonPositiveAndNonFiniteValues() {
        assertNull(PositiveMeters.ofOrNull(0f))
        assertNull(PositiveMeters.ofOrNull(-1.5f))
        assertNull(PositiveMeters.ofOrNull(Float.NaN))
        assertNull(PositiveMeters.ofOrNull(Float.POSITIVE_INFINITY))

        val valid = PositiveMeters.ofOrNull(12.5f)
        assertNotNull(valid)
        assertEquals(12.5f, valid!!.value, 1e-5f)
        assertEquals(Meters(12.5f), valid.toMeters())
    }

    @Test
    fun opacityClampsOutOfRangeAndNaNToValidBounds() {
        assertEquals(0f, Opacity.clamped(-0.4f).value, 1e-5f)
        assertFalse(Opacity.clamped(0f).isVisible)
        assertEquals(0f, Opacity.clamped(Float.NaN).value, 1e-5f)
        assertEquals(1f, Opacity.clamped(2.3f).value, 1e-5f)
        assertTrue(Opacity.DEFAULT.isVisible)
        assertEquals(85, Opacity.DEFAULT.percentInt())

        assertNull(Opacity.ofOrNull(-0.01f))
        assertNull(Opacity.ofOrNull(1.01f))
        assertNotNull(Opacity.ofOrNull(0.5f))
    }

    @Test
    fun secondsRejectsNonPositiveAndClampsSafely() {
        assertNull(Seconds.ofOrNull(0f))
        assertNull(Seconds.ofOrNull(-0.1f))
        assertNull(Seconds.ofOrNull(Float.NaN))

        assertEquals(0.001f, Seconds.clamped(0f).value, 1e-6f)
        assertEquals(0.25f, Seconds.clamped(1.5f).value, 1e-6f)
        assertEquals(0.001f, Seconds.clamped(Float.NaN).value, 1e-6f)
    }

    @Test
    fun unitVec3RejectsZeroAndNaNAndNormalizesValidDirections() {
        assertNull(UnitVec3.fromOrNull(Vec3.ZERO))
        assertNull(UnitVec3.fromOrNull(Float.NaN, 1f, 0f))

        val unit = UnitVec3.require(Vec3(3f, 4f, 0f))
        assertEquals(0.6f, unit.x, 1e-5f)
        assertEquals(0.8f, unit.y, 1e-5f)
        assertEquals(1f, unit.toVec3().length(), 1e-5f)
    }

    @Test
    fun unitQuaternionRejectsDegenerateInputAndPreservesUnitLength() {
        assertNull(UnitQuaternion.fromComponentsOrNull(0f, 0f, 0f, 0f))
        assertNull(UnitQuaternion.fromComponentsOrNull(Float.NaN, 0f, 0f, 1f))

        val fallback = UnitQuaternion.fromNormalizedOrIdentity(0f, 0f, 0f, 0f)
        assertEquals(UnitQuaternion.IDENTITY, fallback)

        val normalized = UnitQuaternion.fromNormalizedOrIdentity(2f, -3f, 6f, 4f)
        assertEquals(1f, normalized.length(), 1e-5f)
    }
}
