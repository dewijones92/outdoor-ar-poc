package com.dewijones.outdoorar.ar.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.Vec3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

data class OrientationSample(
    val rawAlignedOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val alignedOrientation: DisplayAlignedRotation = DisplayAlignedRotation.IDENTITY,
    val yaw: Degrees = Degrees.ZERO,
    val pitch: Degrees = Degrees.ZERO,
    val yawNudge: Degrees = Degrees.ZERO,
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

    private val displayRotation = AtomicReference(DisplayRotation.ROTATION_0)
    private val yawNudge = AtomicReference(Degrees.ZERO)
    private val latestRawAlignedOrientation = AtomicReference(DisplayAlignedRotation.IDENTITY)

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
        displayRotation.set(DisplayRotation.fromSurfaceRotation(surfaceRotation))
    }

    fun addYawNudge(delta: Degrees) {
        val updated = (yawNudge.get() + delta).normalizedSigned()
        yawNudge.set(updated)
        emitSample(
            rawAligned = latestRawAlignedOrientation.get(),
            timestampNanos = _orientation.value.timestampNanos,
        )
    }

    fun resetYawNudge() {
        yawNudge.set(Degrees.ZERO)
        emitSample(
            rawAligned = latestRawAlignedOrientation.get(),
            timestampNanos = _orientation.value.timestampNanos,
        )
    }

    fun currentYawNudge(): Degrees = yawNudge.get()

    fun currentDisplayRotation(): DisplayRotation = displayRotation.get()

    fun currentPoseOrNull(): TrackedPose? {
        val sample = _orientation.value
        if (!sample.isTracking || sample.timestampNanos <= 0L) return null
        return TrackedPose(
            orientation = sample.rawAlignedOrientation,
            position = Vec3.ZERO,
            sensorTimestampNanos = sample.timestampNanos,
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR) return
        val sensorRotation = event.toSensorWorldRotationOrNull() ?: return
        val rawAligned =
            RotationMath.toDisplayAligned(
                sensorRotation = sensorRotation,
                displayRotation = displayRotation.get(),
                yawNudge = Degrees.ZERO,
            )
        latestRawAlignedOrientation.set(rawAligned)
        emitSample(rawAligned = rawAligned, timestampNanos = event.timestamp)
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private fun emitSample(
        rawAligned: DisplayAlignedRotation,
        timestampNanos: Long,
    ) {
        val nudge = yawNudge.get()
        val nudged = RotationMath.applyYawNudge(rawAligned, nudge)
        val yawPitch = RotationMath.extractYawPitch(nudged)
        _orientation.value =
            OrientationSample(
                rawAlignedOrientation = rawAligned,
                alignedOrientation = nudged,
                yaw = yawPitch.yaw,
                pitch = yawPitch.pitch,
                yawNudge = nudge,
                sensorAvailable = gameRotationSensor != null,
                isTracking = isRegistered,
                timestampNanos = timestampNanos,
            )
    }
}
