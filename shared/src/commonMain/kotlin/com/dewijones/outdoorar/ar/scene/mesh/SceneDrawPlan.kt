package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.AssetId

sealed interface SceneMeshKey {
    val name: String

    data class Asset(val assetId: AssetId) : SceneMeshKey {
        override val name: String
            get() = assetId.name
    }

    data object SelectionRing : SceneMeshKey {
        override val name: String = "SELECTION_RING"
    }
}

class SceneDraw(
    val mesh: SceneMeshKey,
    val anchorKind: AnchorKind,
    val modelMatrix: FloatArray,
    val highlight: Float,
) {
    val takesShadow: Boolean
        get() = mesh is SceneMeshKey.Asset && anchorKind == AnchorKind.GROUND_6DOF
}

object SceneDrawPlan {
    const val SELECTED_HIGHLIGHT = 0.22f
    const val RING_HIGHLIGHT = 0.35f
    private const val MIN_RING_SCALE = 0.4f
    private const val MAX_RING_SCALE = 4.0f

    fun draws(
        snapshot: SceneRenderSnapshot,
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
    ): List<SceneDraw> =
        snapshot.objects.flatMap { obj ->
            val world = snapshot.transform.toWorld(obj.position, obj.anchorKind)
            val heading = snapshot.transform.headingFor(obj.anchorKind)
            val isSelected = obj.id == snapshot.selectedObjectId
            val scale = obj.scale.value
            val body =
                SceneDraw(
                    mesh = SceneMeshKey.Asset(obj.assetId),
                    anchorKind = obj.anchorKind,
                    modelMatrix = Mat4.turnScaleTranslate(heading + obj.yaw, Vec3(scale, scale, scale), world),
                    highlight = if (isSelected) SELECTED_HIGHLIGHT else 0f,
                )
            val ringedMesh = if (isSelected) meshProvider.meshFor(obj.assetId).takeUnless { it.canBeEntered } else null
            if (ringedMesh == null) {
                listOf(body)
            } else {
                val ringScale = (ringedMesh.boundingRadius * scale).coerceIn(MIN_RING_SCALE, MAX_RING_SCALE)
                val ring =
                    SceneDraw(
                        mesh = SceneMeshKey.SelectionRing,
                        anchorKind = obj.anchorKind,
                        modelMatrix = Mat4.turnScaleTranslate(heading, Vec3(ringScale, 1f, ringScale), world),
                        highlight = RING_HIGHLIGHT,
                    )
                listOf(body, ring)
            }
        }
}
