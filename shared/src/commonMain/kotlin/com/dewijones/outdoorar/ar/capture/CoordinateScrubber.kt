package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.math.abs

class CoordinateScrubber {
    private val knownValues = BoundedBuffer<Double>(MAX_KNOWN_VALUES)

    fun remember(place: GeoOrigin) {
        listOfNotNull(place.latitude.value, place.longitude.value, place.altitudeMeters?.value?.toDouble())
            .filterNot { it in knownValues.toList() }
            .forEach(knownValues::add)
    }

    fun scrub(text: String): String {
        if (text.none { it.isDigit() }) return text
        val withoutLabelled = LABELLED.replace(text) { match -> match.groupValues[1] + REMOVED }
        val withoutBearings = BEARING.replace(withoutLabelled) { match -> match.groupValues[1] + REMOVED }
        val withoutPairs = COORDINATE_PAIR.replace(withoutBearings, REMOVED)
        return PRECISE_NUMBER.replace(withoutPairs) { match ->
            if (isNearAKnownPlace(match.value)) REMOVED else match.value
        }
    }

    private fun isNearAKnownPlace(number: String): Boolean {
        val magnitude = abs(number.toDoubleOrNull() ?: return false)
        return knownValues.toList().any { known -> abs(magnitude - abs(known)) < NEARBY }
    }

    companion object {
        const val REMOVED = "[removed]"
        private const val MAX_KNOWN_VALUES = 300
        private const val NEARBY = 0.02
        private const val NUMBER = "-?[0-9]+(?:[.][0-9]+)?(?:[eE][+-]?[0-9]+)?"

        private val LABELLED =
            Regex(
                "(\\b(?:latitude|longitude|altitude|lat|lon|lng|alt|altitudeMeters|" +
                    "distance_m|shift_x_m|shift_z_m)\"?\\s*[:=]?\\s*)$NUMBER",
                RegexOption.IGNORE_CASE,
            )
        private val BEARING = Regex("(\\bdirection=)[a-z-]+")
        private val COORDINATE_PAIR = Regex("-?[0-9]{1,3}[.][0-9]{4,}[,;\\s]+-?[0-9]{1,3}[.][0-9]{4,}")
        private val PRECISE_NUMBER = Regex("-?[0-9]{1,4}[.][0-9]{3,}")
    }
}

class LocationTrail(private val scrubber: CoordinateScrubber) {
    private var first: GeoOrigin? = null

    fun describe(
        place: GeoOrigin,
        ageMs: Double,
    ): String {
        scrubber.remember(place)
        val start = first ?: place.also { first = it }
        val accuracy = place.accuracyMeters?.value ?: Float.NaN
        return "accuracy_m=${FixedDecimal.format(accuracy, 1)} age_ms=${FixedDecimal.format(ageMs, 0)} " +
            "moved_m=${FixedDecimal.format(start.distanceTo(place).value, 1)}"
    }
}
