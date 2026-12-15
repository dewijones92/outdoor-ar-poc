package com.dewijones.outdoorar.ar.sphere

import android.content.Context
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.PositiveMeters

data class SphereLandmark(
    val id: String,
    val icon: String,
    val label: String,
    val azimuth: Degrees,
    val elevation: Degrees,
    val distance: PositiveMeters,
    val colorHex: String,
)

data class LandmarkManifest(
    val sphereWidth: Int,
    val sphereHeight: Int,
    val landmarks: List<SphereLandmark>,
) {
    companion object {
        const val ASSET_PATH = "garden_landmarks.json"

        fun loadFromAssets(context: Context): LandmarkManifest {
            val json = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
            return parseJson(json)
        }

        fun parseJson(jsonText: String): LandmarkManifest {
            val width = extractNumber(jsonText, "sphereWidth").toInt()
            val height = extractNumber(jsonText, "sphereHeight").toInt()
            require(width > 0 && height > 0) {
                "Manifest sphere dimensions must be positive, got ${width}x$height"
            }

            val objectRegex = Regex("\\{[^{}]*\"id\"\\s*:[^{}]*\\}")
            val landmarks =
                objectRegex.findAll(jsonText).map { match ->
                    val block = match.value
                    SphereLandmark(
                        id = extractString(block, "id"),
                        icon = extractString(block, "icon"),
                        label = extractString(block, "label"),
                        azimuth = Degrees(extractNumber(block, "azimuthDeg")),
                        elevation = Degrees(extractNumber(block, "elevationDeg")),
                        distance = PositiveMeters.require(extractNumber(block, "distanceMeters")),
                        colorHex = extractString(block, "color"),
                    )
                }.toList()

            require(landmarks.isNotEmpty()) { "Landmark manifest must define at least one landmark" }
            return LandmarkManifest(
                sphereWidth = width,
                sphereHeight = height,
                landmarks = landmarks,
            )
        }

        private fun extractNumber(
            jsonBlock: String,
            key: String,
        ): Float {
            val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
            val match = regex.find(jsonBlock) ?: error("Missing numeric manifest field '$key'")
            return match.groupValues[1].toFloat()
        }

        private fun extractString(
            jsonBlock: String,
            key: String,
        ): String {
            val regex = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"")
            val match = regex.find(jsonBlock) ?: error("Missing string manifest field '$key'")
            return match.groupValues[1]
        }
    }
}
