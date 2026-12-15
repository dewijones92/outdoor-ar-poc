package com.dewijones.outdoorar.ar.sensor

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationListenerCompat
import com.dewijones.outdoorar.ar.geo.CompassTrust
import com.dewijones.outdoorar.ar.geo.FixChoice
import com.dewijones.outdoorar.ar.geo.GeoFix
import com.dewijones.outdoorar.ar.geo.GeoFixSelection
import com.dewijones.outdoorar.ar.geo.NorthEstimator
import com.dewijones.outdoorar.ar.geo.NorthReading
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.scene.DeviceLocationProvider
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.toGeoOrigin
import kotlin.math.abs

class SceneSurveyor(
    context: Context,
    private val locationProvider: DeviceLocationProvider,
    private val displayRotation: () -> DisplayRotation,
    private val livePose: (TrackingWorld) -> TrackedPose?,
) : SensorEventListener, LocationListenerCompat {
    private class Survey(
        val world: TrackingWorld,
        val onFinished: (SurveyOutcome) -> Unit,
        var compassTrust: CompassTrust?,
    ) {
        val estimator = NorthEstimator()
        val fixes = mutableListOf<GeoFix>()
        var hasSeenPose = false
        var north: NorthReading.Ready? = null
    }

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationVectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magneticFieldSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val handler = Handler(Looper.getMainLooper())
    private val deadline = Runnable { activeSurvey?.let(::finish) }

    private var activeSurvey: Survey? = null

    fun start(
        world: TrackingWorld,
        onFinished: (SurveyOutcome) -> Unit,
    ) {
        stop()
        val blocker = findBlocker(world)
        if (blocker != null) {
            onFinished(SurveyOutcome.Failed(blocker))
            return
        }
        activeSurvey =
            Survey(
                world = world,
                onFinished = onFinished,
                compassTrust = if (magneticFieldSensor == null) CompassTrust.LOW else null,
            )
        sensorManager.registerListener(this, magneticFieldSensor, SensorManager.SENSOR_DELAY_GAME)
        sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME)
        locationProvider.startUpdates(this)
        handler.postDelayed(deadline, MAX_DURATION_MILLIS)
    }

    fun stop() {
        activeSurvey = null
        handler.removeCallbacks(deadline)
        sensorManager.unregisterListener(this)
        locationProvider.stopUpdates(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val survey = activeSurvey ?: return
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> survey.compassTrust = trustFrom(event.accuracy)
            Sensor.TYPE_ROTATION_VECTOR -> addCompassSample(survey, event)
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    override fun onLocationChanged(location: Location) {
        val survey = activeSurvey ?: return
        val pose = livePose(survey.world) ?: return
        survey.hasSeenPose = true
        survey.fixes +=
            GeoFix(
                position = location.toGeoOrigin(),
                cameraPosition = pose.position,
                measuredAtMillis = location.elapsedRealtimeNanos / NANOS_PER_MILLI,
                ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / NANOS_PER_MILLI,
            )
        finishIfComplete(survey)
    }

    private fun addCompassSample(
        survey: Survey,
        event: SensorEvent,
    ) {
        val pose = livePose(survey.world) ?: return
        survey.hasSeenPose = true
        val trust = survey.compassTrust ?: return
        val trackedAtNanos = pose.sensorTimestampNanos ?: event.timestamp
        if (abs(event.timestamp - trackedAtNanos) > MAX_PAIRING_GAP_NANOS) return
        val compassRotation = event.toSensorWorldRotationOrNull() ?: return
        survey.estimator.add(
            compass = RotationMath.toDisplayAligned(compassRotation, displayRotation()),
            tracked = pose.orientation,
            trust = trust,
            timestampNanos = event.timestamp,
        )
        val north = survey.estimator.finalReadingOrNull() ?: return
        survey.north = north
        sensorManager.unregisterListener(this)
        finishIfComplete(survey)
    }

    private fun finishIfComplete(survey: Survey) {
        val fix = GeoFixSelection.choose(survey.fixes) as? FixChoice.Usable ?: return
        if (!fix.isGoodEnoughToStop) return
        locationProvider.stopUpdates(this)
        if (survey.north != null) finish(survey)
    }

    private fun finish(survey: Survey) {
        stop()
        val outcome =
            if (survey.hasSeenPose) {
                SurveyOutcome.from(
                    fix = GeoFixSelection.choose(survey.fixes),
                    north = survey.north ?: survey.estimator.reading(),
                    declinationAt = ::declinationAt,
                )
            } else {
                SurveyOutcome.Failed(SurveyProblem.NotTracking)
            }
        survey.onFinished(outcome)
    }

    private fun findBlocker(world: TrackingWorld): SurveyProblem? =
        when {
            !world.canBeSurveyed -> SurveyProblem.NotTracking
            !locationProvider.hasPreciseLocationPermission() -> SurveyProblem.PermissionMissing
            !locationProvider.isLocationTurnedOn -> SurveyProblem.LocationOff
            rotationVectorSensor == null -> SurveyProblem.NoCompass
            else -> null
        }

    private fun declinationAt(position: GeoOrigin): Degrees =
        Degrees(
            GeomagneticField(
                position.latitude.value.toFloat(),
                position.longitude.value.toFloat(),
                position.altitudeMeters?.value ?: 0f,
                System.currentTimeMillis(),
            ).declination,
        )

    private fun trustFrom(accuracy: Int): CompassTrust =
        when (accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,
            -> CompassTrust.GOOD
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> CompassTrust.LOW
            else -> CompassTrust.UNRELIABLE
        }

    private companion object {
        const val MAX_DURATION_MILLIS = 15_000L
        const val MAX_PAIRING_GAP_NANOS = 100_000_000L
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
