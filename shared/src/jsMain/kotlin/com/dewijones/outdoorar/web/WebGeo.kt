package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude

internal fun geoOriginOrNull(
    latitude: Double,
    longitude: Double,
    altitude: Double,
    accuracy: Double,
): GeoOrigin? {
    return GeoOrigin(
        latitude = Latitude.ofOrNull(latitude) ?: return null,
        longitude = Longitude.ofOrNull(longitude) ?: return null,
        altitudeMeters = if (altitude.isFinite()) Meters(altitude.toFloat()) else null,
        accuracyMeters = PositiveMeters.ofOrNull(accuracy.toFloat()),
    )
}
