package com.dewijones.outdoorar.ar.light

import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.math.abs
import kotlin.math.exp

enum class LightSource(val label: String) {
    NEUTRAL("neutral"),
    CAMERA("camera"),
    PHONE("phone"),
}

data class LightState(
    val source: LightSource = LightSource.NEUTRAL,
    val target: LightEstimate = LightEstimate.NEUTRAL,
    val shown: LightEstimate = LightEstimate.NEUTRAL,
    val atMs: Double? = null,
)

sealed interface LightAction {
    data class Estimated(
        val source: LightSource,
        val estimate: LightEstimate?,
    ) : LightAction

    data object SourceGone : LightAction

    data class TimePassed(val nowMs: Double) : LightAction
}

object LightReducer {
    private const val SMALLEST_BRIGHTNESS_CHANGE = 0.04f
    private const val SMALLEST_WARMTH_CHANGE = 0.12f
    private const val GLIDE_MS = 2_500.0
    private const val LONGEST_STEP_MS = 500.0

    fun reduce(
        state: LightState,
        action: LightAction,
    ): LightState =
        when (action) {
            is LightAction.Estimated -> state.estimated(action)
            is LightAction.SourceGone -> state.copy(source = LightSource.NEUTRAL, target = LightEstimate.NEUTRAL)
            is LightAction.TimePassed -> state.passed(action.nowMs)
        }

    private fun LightState.estimated(action: LightAction.Estimated): LightState {
        val estimate = action.estimate ?: LightEstimate.NEUTRAL
        val isTheSame =
            action.source == source &&
                abs(estimate.brightness - target.brightness) < SMALLEST_BRIGHTNESS_CHANGE &&
                abs(estimate.warmth - target.warmth) < SMALLEST_WARMTH_CHANGE
        return if (isTheSame) this else copy(source = action.source, target = estimate)
    }

    private fun LightState.passed(nowMs: Double): LightState {
        val stepMs = (nowMs - (atMs ?: nowMs)).coerceIn(0.0, LONGEST_STEP_MS)
        return copy(shown = shown.lerp(target, (1.0 - exp(-stepMs / GLIDE_MS)).toFloat()), atMs = nowMs)
    }
}

class LightFollower {
    var state = LightState()
        private set

    private var lastLookAtMs = Double.NEGATIVE_INFINITY
    private var noted = LightState()
    private val news = mutableListOf<String>()

    fun wantsPicture(nowMs: Double): Boolean = nowMs - lastLookAtMs >= PICTURE_EVERY_MS

    fun wantsPhoneLight(nowMs: Double): Boolean = nowMs - lastLookAtMs >= PHONE_LIGHT_EVERY_MS

    fun estimated(
        source: LightSource,
        estimate: LightEstimate?,
        nowMs: Double,
    ) {
        lastLookAtMs = nowMs
        dispatch(LightAction.Estimated(source, estimate))
    }

    fun sourceGone() {
        lastLookAtMs = Double.NEGATIVE_INFINITY
        dispatch(LightAction.SourceGone)
    }

    fun timePassed(nowMs: Double) = dispatch(LightAction.TimePassed(nowMs))

    fun drainNews(): List<String> = news.toList().also { news.clear() }

    private fun dispatch(action: LightAction) {
        state = LightReducer.reduce(state, action)
        val brightnessChange = abs(state.target.brightness - noted.target.brightness)
        val warmthChange = abs(state.target.warmth - noted.target.warmth)
        val isClear = brightnessChange >= CLEAR_BRIGHTNESS_CHANGE || warmthChange >= CLEAR_WARMTH_CHANGE
        if (state.source == noted.source && !isClear) return
        noted = state
        val brightness = FixedDecimal.format(state.target.brightness, 2)
        val warmth = FixedDecimal.format(state.target.warmth, 2)
        news += "dewidebug [light] source=${state.source.label} brightness=$brightness warmth=$warmth"
    }

    companion object {
        const val PICTURE_EVERY_MS = 3_000.0
        const val PHONE_LIGHT_EVERY_MS = 500.0
        private const val CLEAR_BRIGHTNESS_CHANGE = 0.1f
        private const val CLEAR_WARMTH_CHANGE = 0.35f
    }
}
