package com.dewijones.outdoorar.ar.scene

import android.content.Context
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import java.io.File
import java.util.Locale
import java.util.UUID

object SceneJsonCodec {
    fun toJson(scene: ArScene): String =
        buildString {
            append("{\n")
            append("  \"id\": \"").append(escapeJson(scene.id.value)).append("\",\n")
            append("  \"name\": \"").append(escapeJson(scene.name)).append("\",\n")
            scene.origin?.let { appendOrigin(it) }
            scene.sceneNorth?.let { north ->
                append("  \"sceneNorthDeg\": ").append(String.format(Locale.US, "%.3f", north.value)).append(",\n")
            }
            append("  \"calibrationHeadingDeg\": ")
                .append(String.format(Locale.US, "%.3f", scene.calibrationHeading.value)).append(",\n")
            append("  \"createdAtEpochMs\": ").append(scene.createdAtEpochMs).append(",\n")
            append("  \"updatedAtEpochMs\": ").append(scene.updatedAtEpochMs).append(",\n")
            append("  \"objects\": [\n")
            scene.objects.forEachIndexed { idx, obj ->
                append("    {\n")
                append("      \"objId\": \"").append(escapeJson(obj.id.value)).append("\",\n")
                append("      \"assetId\": \"").append(obj.assetId.name).append("\",\n")
                append("      \"x\": ").append(String.format(Locale.US, "%.4f", obj.position.x)).append(",\n")
                append("      \"y\": ").append(String.format(Locale.US, "%.4f", obj.position.y)).append(",\n")
                append("      \"z\": ").append(String.format(Locale.US, "%.4f", obj.position.z)).append(",\n")
                append("      \"yawDeg\": ").append(String.format(Locale.US, "%.3f", obj.yaw.value)).append(",\n")
                append("      \"scale\": ").append(String.format(Locale.US, "%.3f", obj.scale.value)).append(",\n")
                append("      \"anchorKind\": \"").append(obj.anchorKind.name).append("\"\n")
                append("    }")
                if (idx < scene.objects.lastIndex) append(',')
                append('\n')
            }
            append("  ]\n")
            append("}\n")
        }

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
                val objId = extractString(block, "objId") ?: UUID.randomUUID().toString()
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
        append("  \"latitude\": ").append(String.format(Locale.US, "%.7f", origin.latitude.value)).append(",\n")
        append("  \"longitude\": ").append(String.format(Locale.US, "%.7f", origin.longitude.value)).append(",\n")
        origin.altitudeMeters?.let { alt ->
            append("  \"altitudeMeters\": ").append(String.format(Locale.US, "%.2f", alt.value)).append(",\n")
        }
        origin.accuracyMeters?.let { acc ->
            append("  \"accuracyMeters\": ").append(String.format(Locale.US, "%.2f", acc.value)).append(",\n")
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

class SceneRepository(
    private val scenesDir: File,
) {
    fun create(
        name: String,
        origin: GeoOrigin? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ArScene {
        val scene =
            ArScene(
                id = SceneId("scene_${UUID.randomUUID().toString().take(8)}"),
                name = name.trim().ifEmpty { "Untitled Scene" },
                origin = origin,
                calibrationHeading = Degrees.ZERO,
                createdAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
                objects = emptyList(),
            )
        save(scene)
        return scene
    }

    fun listAll(): List<ArScene> {
        if (!scenesDir.isDirectory) return emptyList()
        return scenesDir.listFiles { file -> file.isFile && file.extension == "json" }
            .orEmpty()
            .mapNotNull { file -> runCatching { SceneJsonCodec.parseJson(file.readText(Charsets.UTF_8)) }.getOrNull() }
            .sortedByDescending { it.updatedAtEpochMs }
    }

    fun load(id: SceneId): ArScene? {
        val file = sceneFile(id)
        if (!file.isFile) return null
        return runCatching { SceneJsonCodec.parseJson(file.readText(Charsets.UTF_8)) }.getOrNull()
    }

    fun save(scene: ArScene): ArScene {
        if (!scenesDir.exists()) scenesDir.mkdirs()
        sceneFile(scene.id).writeText(SceneJsonCodec.toJson(scene), Charsets.UTF_8)
        return scene
    }

    fun rename(
        id: SceneId,
        newName: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ArScene? {
        val existing = load(id) ?: return null
        val updated =
            existing.copy(
                name = newName.trim().ifEmpty { existing.name },
                updatedAtEpochMs = nowEpochMs,
            )
        return save(updated)
    }

    fun duplicate(
        id: SceneId,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ArScene? {
        val existing = load(id) ?: return null
        val copy =
            existing.copy(
                id = SceneId("scene_${UUID.randomUUID().toString().take(8)}"),
                name = "${existing.name} Copy",
                createdAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
                objects =
                    existing.objects.map { obj ->
                        obj.copy(id = PlacedObjectId("obj_${UUID.randomUUID().toString().take(8)}"))
                    },
            )
        return save(copy)
    }

    fun delete(id: SceneId): Boolean = sceneFile(id).delete()

    fun exportJson(id: SceneId): String? = load(id)?.let { SceneJsonCodec.toJson(it) }

    private fun sceneFile(id: SceneId): File {
        val safeName = id.value.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        return File(scenesDir, "$safeName.json")
    }

    companion object {
        fun defaultDir(context: Context): File = File(context.filesDir, "scenes")
    }
}
