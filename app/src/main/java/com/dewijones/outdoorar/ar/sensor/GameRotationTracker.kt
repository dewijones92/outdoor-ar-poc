package com.dewijones.outdoorar.ar.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.dewijones.outdoorar.ar.math.Quaternion
import com.dewijones.outdoorar.ar.math.RotationMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

data class OrientationSample(
    val rawWorldFromCamera: Quaternion = Quaternion.IDENTITY,
    val worldFromCamera: Quaternion = Quaternion.IDENTITY,
    val yawDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val yawNudgeDegrees: Float = 0f,
    val sensorAvailable: Boolean = true,
    val isTracking: Boolean = false,
    val timestampNanos: Long = 0L,
)

class GameRotationTracker(
    context: Context,
) : SensorEventListener {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    // Magnetometer-free fusion avoids compass jumps near steel fence posts, poles, and vehicles.
    private val gameRotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val displayRotationDegrees = AtomicInteger(0)
    private val yawNudgeDegrees = AtomicReference(0f)
    private val latestRawOpenGlOrientation = AtomicReference(Quaternion.IDENTITY)

    @Volatile
    private var isRegistered = false

    private val _orientation =
        MutableStateFlow(
            OrientationSample(sensorAvailable = gameRotationSensor != null),
        )
    val orientation: StateFlow<OrientationSample> = _orientation.asStateFlow()

    val isSensorAvailable: Boolean
        get() = gameRotationSensor != null

    fun start(surfaceRotation: Int = Surface.ROTATION_0) {
        updateDisplayRotation(surfaceRotation)
        val sensor =
            gameRotationSensor ?: run {
                _orientation.value = _orientation.value.copy(sensorAvailable = false, isTracking = false)
                return
            }
        if (isRegistered) return
        val registered =
            sensorManager.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_GAME,
            )
        isRegistered = registered
        _orientation.value =
            _orientation.value.copy(
                sensorAvailable = true,
                isTracking = registered,
            )
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager.unregisterListener(this)
        isRegistered = false
        _orientation.value = _orientation.value.copy(isTracking = false)
    }

    fun updateDisplayRotation(surfaceRotation: Int) {
        displayRotationDegrees.set(surfaceRotationToDegrees(surfaceRotation))
    }

    fun addYawNudge(deltaDegrees: Float) {
        val updated = RotationMath.normalizeSignedAngleDegrees(yawNudgeDegrees.get() + deltaDegrees)
        yawNudgeDegrees.set(updated)
        emitSample(
            rawOpenGl = latestRawOpenGlOrientation.get(),
            timestampNanos = _orientation.value.timestampNanos,
        )
    }

    fun resetYawNudge() {
        yawNudgeDegrees.set(0f)
        emitSample(
            rawOpenGl = latestRawOpenGlOrientation.get(),
            timestampNanos = _orientation.value.timestampNanos,
        )
    }

    fun currentYawNudgeDegrees(): Float = yawNudgeDegrees.get()

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR) return
        if (event.values.size < 3) return

        val rw = if (event.values.size >= 4) event.values[3] else null
        val sensorQuat =
            RotationMath.rotationVectorToQuaternion(
                rx = event.values[0],
                ry = event.values[1],
                rz = event.values[2],
                rw = rw,
            )
        val rawOpenGl =
            RotationMath.androidRotationVectorToOpenGlWorld(
                sensorQuaternion = sensorQuat,
                displayRotationDegrees = displayRotationDegrees.get(),
                yawNudgeDegrees = 0f,
            )
        latestRawOpenGlOrientation.set(rawOpenGl)
        emitSample(rawOpenGl = rawOpenGl, timestampNanos = event.timestamp)
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private fun emitSample(
        rawOpenGl: Quaternion,
        timestampNanos: Long,
    ) {
        val nudge = yawNudgeDegrees.get()
        val nudged = RotationMath.applyYawNudge(rawOpenGl, nudge)
        val yawPitch = RotationMath.extractYawPitchDegrees(nudged)
        _orientation.value =
            OrientationSample(
                rawWorldFromCamera = rawOpenGl,
                worldFromCamera = nudged,
                yawDegrees = yawPitch.yawDegrees,
                pitchDegrees = yawPitch.pitchDegrees,
                yawNudgeDegrees = nudge,
                sensorAvailable = gameRotationSensor != null,
                isTracking = isRegistered,
                timestampNanos = timestampNanos,
            )
    }

    companion object {
        fun surfaceRotationToDegrees(surfaceRotation: Int): Int =
            when (surfaceRotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
    }
}
