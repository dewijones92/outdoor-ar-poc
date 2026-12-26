@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.capability.DeviceCapability
import com.dewijones.outdoorar.ar.capability.InstallAdvice
import com.dewijones.outdoorar.ar.math.LensSetup
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.mesh.AssetPicture
import com.dewijones.outdoorar.ar.scene.mesh.MeshData
import com.dewijones.outdoorar.ar.scene.mesh.ProceduralMeshCatalog
import com.dewijones.outdoorar.ar.scene.mesh.SceneMeshKey
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectShaders
import com.dewijones.outdoorar.ar.state.SceneStorageText

@JsExport
class WebCapabilityText(
    val id: String,
    val title: String,
    val missing: String,
    val meaning: String,
    val details: String,
    val whatToDo: String,
)

@JsExport
class WebAsset(
    val id: String,
    val name: String,
    val category: String,
)

@JsExport
class WebMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val surfaces: FloatArray,
    val vertexCount: Int,
    val shadowDiscVertices: Int,
)

@JsExport
class WebShaders {
    val vertex: String = SceneObjectShaders.VERTEX
    val fragment: String = SceneObjectShaders.FRAGMENT_WITH_SHADOWS
    val positionAttribute: String = SceneObjectShaders.POSITION_ATTRIBUTE
    val normalAttribute: String = SceneObjectShaders.NORMAL_ATTRIBUTE
    val colorAttribute: String = SceneObjectShaders.COLOR_ATTRIBUTE
    val surfaceAttribute: String = SceneObjectShaders.SURFACE_ATTRIBUTE
    val mvpUniform: String = SceneObjectShaders.MVP_UNIFORM
    val modelUniform: String = SceneObjectShaders.MODEL_UNIFORM
    val highlightUniform: String = SceneObjectShaders.HIGHLIGHT_UNIFORM
}

@JsExport
class WebInstallAdvice(
    val id: String,
    val text: String,
)

@JsExport
class WebShellTexts {
    val notSaved: String = SceneStorageText.NOT_SAVED
    val changedElsewhere: String = SceneStorageText.CHANGED_ELSEWHERE
    val deletedElsewhere: String = SceneStorageText.DELETED_ELSEWHERE
    val startFailed: String = SceneStorageText.START_FAILED
    val lensMeasured: String = LensSetup.MEASURED
    val lensReset: String = LensSetup.RESET
}

@JsExport
fun capabilityTexts(): Array<WebCapabilityText> =
    DeviceCapability.entries
        .map { capability ->
            WebCapabilityText(
                id = capability.id,
                title = capability.title,
                missing = capability.missing,
                meaning = capability.meaning,
                details = capability.details,
                whatToDo = capability.whatToDo,
            )
        }.toTypedArray()

@JsExport
fun assetCatalog(): Array<WebAsset> =
    AssetId.entries
        .map { asset -> WebAsset(id = asset.name, name = asset.displayName, category = asset.category.displayName) }
        .toTypedArray()

@JsExport
fun meshFor(key: String): WebMesh? {
    val mesh =
        if (key == SceneMeshKey.SelectionRing.name) {
            ProceduralMeshCatalog.buildSelectionRingMesh()
        } else {
            AssetId.entries.firstOrNull { it.name == key }?.let(ProceduralMeshCatalog::meshFor)
        }
    return mesh?.toWebMesh()
}

@JsExport
fun assetPicture(assetId: String): WebDraw? {
    val asset = AssetId.entries.firstOrNull { it.name == assetId } ?: return null
    val picture = AssetPicture.of(ProceduralMeshCatalog.meshFor(asset))
    return WebDraw(
        meshKey = asset.name,
        mvpMatrix = picture.mvpMatrix,
        modelMatrix = picture.modelMatrix,
        highlight = 0f,
        takesShadow = false,
    )
}

@JsExport
fun installAdvice(
    canOffer: Boolean,
    isInstalled: Boolean,
    isApplePhone: Boolean,
    wasDismissed: Boolean,
): WebInstallAdvice {
    val advice = InstallAdvice.forBrowser(canOffer, isInstalled, isApplePhone, wasDismissed)
    return WebInstallAdvice(id = advice.id, text = advice.text)
}

private fun MeshData.toWebMesh(): WebMesh =
    WebMesh(
        positions = positions,
        normals = normals,
        colors = colors,
        surfaces = surfaces,
        vertexCount = vertexCount,
        shadowDiscVertices = shadowDiscVertices,
    )
