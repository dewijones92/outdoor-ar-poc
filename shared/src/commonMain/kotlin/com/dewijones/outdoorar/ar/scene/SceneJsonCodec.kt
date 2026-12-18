package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.text.FixedDecimal
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

object SceneJsonCodec {
    fun toJson(scene: ArScene): String =
        buildString {
            append("{\n")
            append("  \"id\": \"").append(escapeJson(scene.id.value)).append("\",\n")
            append("  \"name\": \"").append(escapeJson(scene.name)).append("\",\n")
            scene.origin?.let { appendOrigin(it) }
            scene.sceneNorth?.let { north ->
                append("  \"sceneNorthDeg\": ").append(FixedDecimal.format(north.value, 3)).append(",\n")
            }
            append("  \"calibrationHeadingDeg\": ")
                .append(FixedDecimal.format(scene.calibrationHeading.value, 3)).append(",\n")
            append("  \"createdAtEpochMs\": ").append(scene.createdAtEpochMs).append(",\n")
            append("  \"updatedAtEpochMs\": ").append(scene.updatedAtEpochMs).append(",\n")
            append("  \"objects\": [\n")
            scene.objects.forEachIndexed { idx, obj ->
                append("    {\n")
                append("      \"objId\": \"").append(escapeJson(obj.id.value)).append("\",\n")
                append("      \"assetId\": \"").append(obj.assetId.name).append("\",\n")
                append("      \"x\": ").append(FixedDecimal.format(obj.position.x, 4)).append(",\n")
                append("      \"y\": ").append(FixedDecimal.format(obj.position.y, 4)).append(",\n")
                append("      \"z\": ").append(FixedDecimal.format(obj.position.z, 4)).append(",\n")
                append("      \"yawDeg\": ").append(FixedDecimal.format(obj.yaw.value, 3)).append(",\n")
                append("      \"scale\": ").append(FixedDecimal.format(obj.scale.value, 3)).append(",\n")
                append("      \"anchorKind\": \"").append(obj.anchorKind.name).append("\"\n")
                append("    }")
                if (idx < scene.objects.lastIndex) append(',')
                append('\n')
            }
            append("  ]\n")
            append("}\n")
        }

    @OptIn(ExperimentalUuidApi::class)
    fun parseJson(jsonText: String): ArScene {
        val header = jsonText.substringBefore("\"objects\"")
        val id = extractString(header, "id") ?: error("Missing scene id")
        val name = extractString(header, "name") ?: "Untitled Scene"
        val sceneNorth = extractDouble(header, "sceneNorthDeg")?.let { Degrees(it.toFloat()) }
        val heading = Degrees((extractDouble(header, "calibrationHeadingDeg") ?: 0.0).toFloat())
        val createdAt = extractLong(header, "createdAtEpochMs") ?: 0L
        val updatedAt = extractLong(header, "updatedAtEpochMs") ?: 0L

        val objectsBlock = jsonText.substringAfter("\"objects\"", "")
        val objRegex = Regex("\\{[^{}]*\"objId\"\\s*:[^{}]*\\}")
        val objects =
            objRegex.findAll(objectsBlock).map { match ->
                val block = match.value
                val objId = extractString(block, "objId") ?: Uuid.random().toString()
                val asset = AssetId.fromNameOrDefault(extractString(block, "assetId").orEmpty())
                val x = (extractDouble(block, "x") ?: 0.0).toFloat()
                val y = (extractDouble(block, "y") ?: 0.0).toFloat()
                val z = (extractDouble(block, "z") ?: -3.0).toFloat()
                val yaw = Degrees((extractDouble(block, "yawDeg") ?: 0.0).toFloat())
                val scale = PositiveScale.clamped((extractDouble(block, "scale") ?: 1.0).toFloat())
                val kind = AnchorKind.fromNameOrDefault(extractString(block, "anchorKind").orEmpty())
                PlacedObject(
                    id = PlacedObjectId(objId),
                    assetId = asset,
                    position = SceneOffsetMeters(x, y, z),
                    yaw = yaw,
                    scale = scale,
                    anchorKind = kind,
                )
            }.toList()

        return ArScene(
            id = SceneId(id),
            name = name,
            origin = parseOrigin(header),
            sceneNorth = sceneNorth,
            calibrationHeading = heading,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
            objects = objects,
        )
    }

    private fun StringBuilder.appendOrigin(origin: GeoOrigin) {
        append("  \"latitude\": ").append(FixedDecimal.format(origin.latitude.value, 7)).append(",\n")
        append("  \"longitude\": ").append(FixedDecimal.format(origin.longitude.value, 7)).append(",\n")
        origin.altitudeMeters?.let { alt ->
            append("  \"altitudeMeters\": ").append(FixedDecimal.format(alt.value, 2)).append(",\n")
        }
        origin.accuracyMeters?.let { acc ->
            append("  \"accuracyMeters\": ").append(FixedDecimal.format(acc.value, 2)).append(",\n")
        }
    }

    private fun parseOrigin(header: String): GeoOrigin? {
        val latitude = extractDouble(header, "latitude")?.let { Latitude.ofOrNull(it) } ?: return null
        val longitude = extractDouble(header, "longitude")?.let { Longitude.ofOrNull(it) } ?: return null
        return GeoOrigin(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = extractDouble(header, "altitudeMeters")?.let { Meters(it.toFloat()) },
            accuracyMeters = extractDouble(header, "accuracyMeters")?.let { PositiveMeters.ofOrNull(it.toFloat()) },
        )
    }

    private fun extractString(
        text: String,
        key: String,
    ): String? {
        val regex = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        return regex.find(text)?.groupValues?.get(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\n", "\n")
            ?.replace("\\\\", "\\")
    }

    private fun extractDouble(
        text: String,
        key: String,
    ): Double? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)")
        return regex.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun extractLong(
        text: String,
        key: String,
    ): Long? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+)")
        return regex.find(text)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun escapeJson(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
}
