package com.dewijones.outdoorar.ar.math

import kotlin.jvm.JvmInline
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val RAD_TO_DEG = (180.0 / PI).toFloat()
private const val DEG_TO_RAD_DOUBLE = PI / 180.0
private const val RAD_TO_DEG_DOUBLE = 180.0 / PI

@JvmInline
value class PreciseDegrees(val value: Double) : Comparable<PreciseDegrees> {
    override fun compareTo(other: PreciseDegrees): Int = value.compareTo(other.value)

    operator fun plus(other: PreciseDegrees): PreciseDegrees = PreciseDegrees(value + other.value)

    operator fun minus(other: PreciseDegrees): PreciseDegrees = PreciseDegrees(value - other.value)

    operator fun div(divisor: Double): PreciseDegrees = PreciseDegrees(value / divisor)

    fun toRadians(): PreciseRadians = PreciseRadians(value * DEG_TO_RAD_DOUBLE)

    fun toFloatDegrees(): Degrees = Degrees(value.toFloat())
}

@JvmInline
value class PreciseRadians(val value: Double) {
    operator fun div(divisor: Double): PreciseRadians = PreciseRadians(value / divisor)

    fun toDegrees(): PreciseDegrees = PreciseDegrees(value * RAD_TO_DEG_DOUBLE)
}

@JvmInline
value class Degrees(val value: Float) : Comparable<Degrees> {
    operator fun plus(other: Degrees): Degrees = Degrees(value + other.value)

    operator fun minus(other: Degrees): Degrees = Degrees(value - other.value)

    operator fun unaryMinus(): Degrees = Degrees(-value)

    operator fun times(scalar: Float): Degrees = Degrees(value * scalar)

    override fun compareTo(other: Degrees): Int = value.compareTo(other.value)

    fun toRadians(): Radians = Radians(value * DEG_TO_RAD)

    fun abs(): Degrees = Degrees(abs(value))

    fun normalizedSigned(): Degrees {
        var normalized = ((value + 180f) % 360f + 360f) % 360f - 180f
        if (normalized == -180f) {
            normalized = 180f
        }
        return Degrees(normalized)
    }

    companion object {
        val ZERO = Degrees(0f)
    }
}

@JvmInline
value class Radians(val value: Float) : Comparable<Radians> {
    operator fun plus(other: Radians): Radians = Radians(value + other.value)

    operator fun minus(other: Radians): Radians = Radians(value - other.value)

    operator fun unaryMinus(): Radians = Radians(-value)

    operator fun times(scalar: Float): Radians = Radians(value * scalar)

    override fun compareTo(other: Radians): Int = value.compareTo(other.value)

    fun toDegrees(): Degrees = Degrees(value * RAD_TO_DEG)

    companion object {
        val ZERO = Radians(0f)
    }
}

@JvmInline
value class Meters(val value: Float) : Comparable<Meters> {
    operator fun plus(other: Meters): Meters = Meters(value + other.value)

    operator fun minus(other: Meters): Meters = Meters(value - other.value)

    override fun compareTo(other: Meters): Int = value.compareTo(other.value)

    fun toPositiveOrNull(): PositiveMeters? = PositiveMeters.ofOrNull(value)

    companion object {
        val ZERO = Meters(0f)
    }
}

@JvmInline
value class PositiveMeters private constructor(val value: Float) : Comparable<PositiveMeters> {
    fun toMeters(): Meters = Meters(value)

    override fun compareTo(other: PositiveMeters): Int = value.compareTo(other.value)

    companion object {
        fun ofOrNull(value: Float): PositiveMeters? =
            if (value.isFinite() && value > 0f) PositiveMeters(value) else null

        fun require(value: Float): PositiveMeters {
            require(value.isFinite() && value > 0f) {
                "PositiveMeters requires a finite value > 0, got $value"
            }
            return PositiveMeters(value)
        }
    }
}

@JvmInline
value class Opacity private constructor(val value: Float) : Comparable<Opacity> {
    val isVisible: Boolean
        get() = value > VISIBILITY_EPSILON

    fun percentInt(): Int = (value * 100f).roundToInt()

    override fun compareTo(other: Opacity): Int = value.compareTo(other.value)

    companion object {
        private const val VISIBILITY_EPSILON = 0.001f

        val TRANSPARENT = Opacity(0f)
        val DEFAULT = Opacity(0.85f)
        val OPAQUE = Opacity(1f)

        fun clamped(value: Float): Opacity = if (value.isNaN()) TRANSPARENT else Opacity(value.coerceIn(0f, 1f))

        fun ofOrNull(value: Float): Opacity? = if (value.isFinite() && value in 0f..1f) Opacity(value) else null
    }
}

@JvmInline
value class Seconds private constructor(val value: Float) : Comparable<Seconds> {
    override fun compareTo(other: Seconds): Int = value.compareTo(other.value)

    companion object {
        fun ofOrNull(value: Float): Seconds? = if (value.isFinite() && value > 0f) Seconds(value) else null

        fun clamped(
            value: Float,
            min: Float = 0.001f,
            max: Float = 0.25f,
        ): Seconds {
            val safe = if (value.isFinite()) value else min
            return Seconds(safe.coerceIn(min, max))
        }

        fun require(value: Float): Seconds {
            require(value.isFinite() && value > 0f) {
                "Seconds requires a finite value > 0, got $value"
            }
            return Seconds(value)
        }
    }
}

enum class DisplayRotation(val degrees: Degrees) {
    ROTATION_0(Degrees(0f)),
    ROTATION_90(Degrees(90f)),
    ROTATION_180(Degrees(180f)),
    ROTATION_270(Degrees(270f)),
    ;

    companion object {
        fun fromSurfaceRotation(surfaceRotation: Int): DisplayRotation =
            when (surfaceRotation) {
                1 -> ROTATION_90
                2 -> ROTATION_180
                3 -> ROTATION_270
                else -> ROTATION_0
            }

        fun fromDegrees(degrees: Int): DisplayRotation =
            when (((degrees % 360) + 360) % 360) {
                90 -> ROTATION_90
                180 -> ROTATION_180
                270 -> ROTATION_270
                else -> ROTATION_0
            }
    }
}
