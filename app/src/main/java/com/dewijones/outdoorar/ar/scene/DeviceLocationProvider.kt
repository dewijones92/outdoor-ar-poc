package com.dewijones.outdoorar.ar.scene

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters

class DeviceLocationProvider(
    private val context: Context,
) {
    fun hasLocationPermission(): Boolean {
        val fine =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val coarse =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun lastKnownGeoOrigin(): GeoOrigin? {
        if (!hasLocationPermission()) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers =
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )
        val bestLocation =
            providers
                .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                .minWithOrNull(compareBy<Location> { it.accuracy }.thenByDescending { it.time })
                ?: return null

        return GeoOrigin(
            latitude = Latitude.clamped(bestLocation.latitude),
            longitude = Longitude.clamped(bestLocation.longitude),
            altitudeMeters = if (bestLocation.hasAltitude()) Meters(bestLocation.altitude.toFloat()) else null,
            accuracyMeters = if (bestLocation.hasAccuracy()) PositiveMeters.ofOrNull(bestLocation.accuracy) else null,
        )
    }
}
