package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PreciseRadians
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Magnetic declination from the World Magnetic Model 2025 (WMM2025, epoch 2025.0, coefficients
 * dated 11/13/2024, valid through 2029): the angle to add to a magnetic north reading to get true
 * north. This is the same model Android's `GeomagneticField` implements, computed here so the web
 * brain surveys against the same north as the Android app; without it a scene saved in the browser
 * sat rotated by the local declination when either app found it again.
 *
 * The Gauss coefficients below are the published WMM2025 set, generated from the official
 * `WMM.COF`; the synthesis follows the model's reference algorithm (Schmidt semi-normalised
 * Legendre functions, WGS84 geodetic-to-geocentric conversion) and is checked against the model's
 * official test values in `MagneticDeclinationTest`. Refresh the coefficients when the next model
 * is published (due 2030).
 */
object MagneticDeclination {
    private const val EPOCH = 2025.0
    private const val MAX_DEGREE = 12
    private const val TERMS = (MAX_DEGREE + 1) * (MAX_DEGREE + 2) / 2
    private const val SEMI_MAJOR_KM = 6378.137
    private const val SEMI_MINOR_KM = 6356.7523142
    private const val MEAN_RADIUS_KM = 6371.2
    private const val ECCENTRICITY_SQ = 1.0 - SEMI_MINOR_KM * SEMI_MINOR_KM / (SEMI_MAJOR_KM * SEMI_MAJOR_KM)
    private const val POLE_COS_LIMIT = 1e-10

    fun at(
        origin: GeoOrigin,
        decimalYear: Double,
    ): Degrees {
        val yearsPastEpoch = decimalYear - EPOCH
        val g = DoubleArray(TERMS) { i -> MAIN_G[i] + yearsPastEpoch * SECULAR_G[i] }
        val h = DoubleArray(TERMS) { i -> MAIN_H[i] + yearsPastEpoch * SECULAR_H[i] }

        val latitude = origin.latitude.degrees
        val longitude = origin.longitude.degrees
        val altitudeKm = (origin.altitudeMeters?.value ?: 0f).toDouble() / 1000.0

        // WGS84 geodetic to geocentric, as in the reference algorithm.
        val latitudeRadians = latitude.toRadians()
        val cosLat = cos(latitudeRadians.value)
        val sinLat = sin(latitudeRadians.value)
        val rc = SEMI_MAJOR_KM / sqrt(1.0 - ECCENTRICITY_SQ * sinLat * sinLat)
        val xp = (rc + altitudeKm) * cosLat
        val zp = (rc * (1.0 - ECCENTRICITY_SQ) + altitudeKm) * sinLat
        val radius = sqrt(xp * xp + zp * zp)
        val geocentricLatitude = PreciseRadians(asin(zp / radius)).toDegrees()

        val (pcup, dpcup) = legendre(sin(geocentricLatitude.toRadians().value))

        val longitudeRadians = longitude.toRadians()
        val cosLon = cos(longitudeRadians.value)
        val sinLon = sin(longitudeRadians.value)
        val cosMl = DoubleArray(MAX_DEGREE + 1)
        val sinMl = DoubleArray(MAX_DEGREE + 1)
        cosMl[0] = 1.0
        if (MAX_DEGREE >= 1) {
            cosMl[1] = cosLon
            sinMl[1] = sinLon
        }
        for (m in 2..MAX_DEGREE) {
            cosMl[m] = cosMl[m - 1] * cosLon - sinMl[m - 1] * sinLon
            sinMl[m] = cosMl[m - 1] * sinLon + sinMl[m - 1] * cosLon
        }
        val radiusPower = DoubleArray(MAX_DEGREE + 1)
        radiusPower[0] = (MEAN_RADIUS_KM / radius) * (MEAN_RADIUS_KM / radius)
        for (n in 1..MAX_DEGREE) radiusPower[n] = radiusPower[n - 1] * (MEAN_RADIUS_KM / radius)

        var bx = 0.0
        var by = 0.0
        var bz = 0.0
        for (n in 1..MAX_DEGREE) {
            for (m in 0..n) {
                val i = term(n, m)
                val gr = g[i] * cosMl[m] + h[i] * sinMl[m]
                bz -= radiusPower[n] * gr * (n + 1) * pcup[i]
                by += radiusPower[n] * (g[i] * sinMl[m] - h[i] * cosMl[m]) * m * pcup[i]
                bx -= radiusPower[n] * gr * dpcup[i]
            }
        }
        val cosGeocentric = cos(geocentricLatitude.toRadians().value)
        by =
            if (abs(cosGeocentric) > POLE_COS_LIMIT) {
                by / cosGeocentric
            } else {
                poleEast(g, h, radiusPower, sinMl, cosMl, sin(geocentricLatitude.toRadians().value))
            }

        // Rotate the field from the geocentric frame into the geodetic frame.
        val psi = (geocentricLatitude - latitude).toRadians()
        val bxGeodetic = bx * cos(psi.value) - bz * sin(psi.value)
        return Degrees(PreciseRadians(atan2(by, bxGeodetic)).toDegrees().value.toFloat())
    }

    /** The east component at the pole, where the plain summation divides by cos(geocentric latitude). */
    private fun poleEast(
        g: DoubleArray,
        h: DoubleArray,
        radiusPower: DoubleArray,
        sinMl: DoubleArray,
        cosMl: DoubleArray,
        sinGeocentric: Double,
    ): Double {
        var by = 0.0
        var norm1 = 1.0
        val pcupS = DoubleArray(MAX_DEGREE + 1)
        pcupS[0] = 1.0
        for (n in 1..MAX_DEGREE) {
            val i = term(n, 1)
            val norm2 = norm1 * (2 * n - 1) / n
            val norm3 = norm2 * sqrt(2.0 * n / (n + 1))
            norm1 = norm2
            if (n == 1) {
                pcupS[n] = pcupS[n - 1]
            } else {
                val k = ((n - 1) * (n - 1) - 1).toDouble() / ((2 * n - 1) * (2 * n - 3))
                pcupS[n] = sinGeocentric * pcupS[n - 1] - k * pcupS[n - 2]
            }
            by += radiusPower[n] * (g[i] * sinMl[1] - h[i] * cosMl[1]) * pcupS[n] * norm3
        }
        return by
    }

    /** Schmidt semi-normalised associated Legendre functions and their derivatives, reference recursion. */
    private fun legendre(x: Double): Pair<DoubleArray, DoubleArray> {
        val z = sqrt((1.0 - x) * (1.0 + x))
        val pcup = DoubleArray(TERMS)
        val dpcup = DoubleArray(TERMS)
        pcup[0] = 1.0
        for (n in 1..MAX_DEGREE) {
            for (m in 0..n) {
                val i = term(n, m)
                when {
                    n == m -> {
                        val i1 = term(n - 1, m - 1)
                        pcup[i] = z * pcup[i1]
                        dpcup[i] = z * dpcup[i1] + x * pcup[i1]
                    }
                    n == 1 && m == 0 -> {
                        val i1 = term(0, 0)
                        pcup[i] = x * pcup[i1]
                        dpcup[i] = x * dpcup[i1] - z * pcup[i1]
                    }
                    m > n - 2 -> {
                        val i2 = term(n - 1, m)
                        pcup[i] = x * pcup[i2]
                        dpcup[i] = x * dpcup[i2] - z * pcup[i2]
                    }
                    else -> {
                        val i1 = term(n - 2, m)
                        val i2 = term(n - 1, m)
                        val k = ((n - 1) * (n - 1) - m * m).toDouble() / ((2 * n - 1) * (2 * n - 3))
                        pcup[i] = x * pcup[i2] - k * pcup[i1]
                        dpcup[i] = x * dpcup[i2] - z * pcup[i2] - k * dpcup[i1]
                    }
                }
            }
        }
        val norms = DoubleArray(TERMS)
        norms[0] = 1.0
        for (n in 1..MAX_DEGREE) {
            norms[term(n, 0)] = norms[term(n - 1, 0)] * (2 * n - 1) / n
            for (m in 1..n) {
                norms[term(n, m)] =
                    norms[term(n, m - 1)] * sqrt((n - m + 1) * (if (m == 1) 2.0 else 1.0) / (n + m))
            }
        }
        for (n in 1..MAX_DEGREE) {
            for (m in 0..n) {
                val i = term(n, m)
                pcup[i] *= norms[i]
                dpcup[i] *= -norms[i]
            }
        }
        return pcup to dpcup
    }

    private fun term(
        n: Int,
        m: Int,
    ): Int = n * (n + 1) / 2 + m

    private val MAIN_G =
        doubleArrayOf(
            0.0, -29351.8, -1410.8, -2556.6, 2951.1, 1649.3,
            1361.0, -2404.1, 1243.8, 453.6, 895.0, 799.5,
            55.7, -281.1, 12.1, -233.2, 368.9, 187.2,
            -138.7, -142.0, 20.9, 64.4, 63.8, 76.9,
            -115.7, -40.9, 14.9, -60.7, 79.5, -77.0,
            -8.8, 59.3, 15.8, 2.5, -11.1, 14.2,
            23.2, 10.8, -17.5, 2.0, -21.7, 16.9,
            15.0, -16.8, 0.9, 4.6, 7.8, 3.0,
            -0.2, -2.5, -13.1, 2.4, 8.6, -8.7,
            -12.9, -1.3, -6.4, 0.2, 2.0, -1.0,
            -0.6, -0.9, 1.5, 0.9, -2.7, -3.9,
            2.9, -1.5, -2.5, 2.4, -0.6, -0.1,
            -0.6, -0.1, 1.1, -1.0, -0.2, 2.6,
            -2.0, -0.2, 0.3, 1.2, -1.3, 0.6,
            0.6, 0.5, -0.1, -0.4, -0.2, -1.3,
            -0.7,
        )

    private val MAIN_H =
        doubleArrayOf(
            0.0, 0.0, 4545.4, 0.0, -3133.6, -815.1,
            0.0, -56.6, 237.5, -549.5, 0.0, 278.6,
            -133.9, 212.0, -375.6, 0.0, 45.4, 220.2,
            -122.9, 43.0, 106.1, 0.0, -18.4, 16.8,
            48.8, -59.8, 10.9, 72.7, 0.0, -48.9,
            -14.4, -1.0, 23.4, -7.4, -25.1, -2.3,
            0.0, 7.1, -12.6, 11.4, -9.7, 12.7,
            0.7, -5.2, 3.9, 0.0, -24.8, 12.2,
            8.3, -3.3, -5.2, 7.2, -0.6, 0.8,
            10.0, 0.0, 3.3, 0.0, 2.4, 5.3,
            -9.1, 0.4, -4.2, -3.8, 0.9, -9.1,
            0.0, 0.0, 2.9, -0.6, 0.2, 0.5,
            -0.3, -1.2, -1.7, -2.9, -1.8, -2.3,
            0.0, -1.3, 0.7, 1.0, -1.4, -0.0,
            0.6, -0.1, 0.8, 0.1, -1.0, 0.1,
            0.2,
        )

    private val SECULAR_G =
        doubleArrayOf(
            0.0, 12.0, 9.7, -11.6, -5.2, -8.0,
            -1.3, -4.2, 0.4, -15.6, -1.6, -2.4,
            -6.0, 5.6, -7.0, 0.6, 1.4, 0.0,
            0.6, 2.2, 0.9, -0.2, -0.4, 0.9,
            1.2, -0.9, 0.3, 0.9, -0.0, -0.1,
            -0.1, 0.5, -0.1, -0.8, -0.8, 0.8,
            -0.1, 0.2, 0.0, 0.5, -0.1, 0.3,
            0.2, -0.0, 0.2, -0.0, -0.1, 0.1,
            0.3, -0.3, 0.0, 0.3, -0.1, 0.1,
            -0.1, 0.1, 0.0, 0.1, 0.1, -0.0,
            -0.3, 0.0, -0.1, -0.1, -0.0, -0.0,
            0.0, -0.0, 0.0, 0.0, 0.0, -0.1,
            0.0, -0.0, -0.1, -0.1, -0.1, -0.1,
            0.0, 0.0, -0.0, -0.0, -0.0, -0.0,
            0.1, -0.0, 0.0, 0.0, -0.1, -0.0,
            -0.1,
        )

    private val SECULAR_H =
        doubleArrayOf(
            0.0, 0.0, -21.5, 0.0, -27.7, -12.1,
            0.0, 4.0, -0.3, -4.1, 0.0, -1.1,
            4.1, 1.6, -4.4, 0.0, -0.5, 2.2,
            0.4, 1.7, 1.9, 0.0, 0.3, -1.6,
            -0.4, 0.9, 0.7, 0.9, 0.0, 0.6,
            0.5, -0.8, 0.0, -1.0, 0.6, -0.2,
            0.0, -0.2, 0.5, -0.4, 0.4, -0.5,
            -0.6, 0.3, 0.2, 0.0, -0.3, 0.3,
            -0.3, 0.3, 0.2, -0.1, -0.2, 0.4,
            0.1, 0.0, 0.0, -0.0, -0.2, 0.1,
            -0.1, 0.1, 0.0, -0.1, 0.2, -0.0,
            0.0, -0.0, 0.1, -0.0, 0.1, -0.0,
            -0.0, 0.1, -0.0, 0.0, 0.0, 0.0,
            0.0, -0.0, 0.0, -0.1, 0.1, -0.0,
            -0.0, -0.0, 0.0, -0.0, -0.0, 0.0,
            -0.1,
        )
}
