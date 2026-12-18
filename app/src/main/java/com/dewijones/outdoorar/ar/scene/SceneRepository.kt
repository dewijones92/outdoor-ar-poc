package com.dewijones.outdoorar.ar.scene

import android.content.Context
import com.dewijones.outdoorar.ar.math.Degrees
import java.io.File
import java.util.UUID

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
                        obj.copy(id = PlacedObjectId.random())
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
