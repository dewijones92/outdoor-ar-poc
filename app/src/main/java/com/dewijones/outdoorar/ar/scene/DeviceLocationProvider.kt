package com.dewijones.outdoorar.ar.scene

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters

class DeviceLocationProvider(
    private val context: Context,
) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    val isLocationTurnedOn: Boolean
        get() = manager != null && LocationManagerCompat.isLocationEnabled(manager)

    fun hasLocationPermission(): Boolean =
        hasPreciseLocationPermission() || isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasPreciseLocationPermission(): Boolean = isGranted(Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    fun lastKnownGeoOrigin(): GeoOrigin? {
        val locations = manager?.takeIf { hasLocationPermission() } ?: return null
        return locations.allProviders
            .mapNotNull { provider -> runCatching { locations.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.toGeoOrigin()
    }

    @SuppressLint("MissingPermission")
    fun startUpdates(listener: LocationListener) {
        if (!hasPreciseLocationPermission() || manager == null) return
        manager.getProviders(true)
            .filterNot { it == LocationManager.PASSIVE_PROVIDER }
            .forEach { provider ->
                manager.requestLocationUpdates(
                    provider,
                    UPDATE_INTERVAL_MILLIS,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            }
    }

    @SuppressLint("MissingPermission")
    fun stopUpdates(listener: LocationListener) {
        manager?.removeUpdates(listener)
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 500L
    }
}

fun Location.toGeoOrigin(): GeoOrigin =
    GeoOrigin(
        latitude = Latitude.clamped(latitude),
        longitude = Longitude.clamped(longitude),
        altitudeMeters = if (hasAltitude()) Meters(altitude.toFloat()) else null,
        accuracyMeters = if (hasAccuracy()) PositiveMeters.ofOrNull(accuracy) else null,
    )
