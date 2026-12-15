package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.GeoOffset
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude

object GeoFixture {
    val HOME =
        GeoOrigin(
            latitude = Latitude.clamped(52.0),
            longitude = Longitude.clamped(-4.0),
            accuracyMeters = PositiveMeters.require(4f),
        )

    fun fromHome(
        east: Float = 0f,
        north: Float = 0f,
    ): GeoOrigin = HOME.displacedBy(GeoOffset(east = Meters(east), north = Meters(north)))

    fun survey(
        phone: GeoOrigin = HOME,
        cameraPosition: Vec3 = Vec3.ZERO,
        trueNorth: Degrees = Degrees.ZERO,
        compassTrust: CompassTrust = CompassTrust.GOOD,
    ): WorldSurvey =
        WorldSurvey(
            phone = phone,
            cameraPosition = cameraPosition,
            trueNorth = trueNorth,
            northSpread = Degrees(1f),
            compassTrust = compassTrust,
            isPositionConfirmed = true,
            isNorthSettled = true,
        )
}
