package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.HalfFov
import com.dewijones.outdoorar.ar.math.Radians
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.PlacedObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

data class OffScreenIndicator(
    val label: String,
    val count: Int,
    val screenX: Float,
    val screenY: Float,
    val angleDegrees: Float,
    val distanceMeters: Int?,
    val isSelected: Boolean,
)

object OffScreenIndicators {
    private const val ZERO_EPSILON = 1e-5f
    private const val CLUSTER_DISTANCE = 0.16f
    private const val MAX_INDICATORS = 4

    fun compute(
        snapshot: SceneRenderSnapshot,
        camera: ViewportCamera,
        meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
    ): List<OffScreenIndicator> {
        if (snapshot.objects.isEmpty()) return emptyList()
        val halfFov = camera.halfFov()
        val candidates =
            snapshot.objects
                .mapNotNull { obj -> candidateFor(obj, snapshot, camera, halfFov, meshProvider) }
                .sortedWith(
                    compareByDescending<Candidate> { it.isSelected }
                        .thenBy { it.distance }
                        .thenBy { it.name },
                )
        return cluster(candidates)
    }

    private fun candidateFor(
        obj: PlacedObject,
        snapshot: SceneRenderSnapshot,
        camera: ViewportCamera,
        halfFov: HalfFov,
        meshProvider: AssetMeshProvider,
    ): Candidate? {
        val mesh = meshProvider.meshFor(obj.assetId)
        val scale = obj.scale.value
        val localCenter = obj.position.translated(dy = mesh.boundingCenterY * scale)
        val worldCenter = snapshot.transform.toWorld(localCenter, obj.anchorKind)
        val cameraPoint =
            when (obj.anchorKind) {
                AnchorKind.GROUND_6DOF -> camera.worldToCamera(worldCenter)
                AnchorKind.SKY_DOME_3DOF -> camera.skyToCamera(worldCenter)
            }
        val distance = cameraPoint.length()
        if (distance <= mesh.boundingRadius * scale) return null
        if (camera.projectCameraPoint(cameraPoint).isInView) return null

        // Use camera-space spherical angles divided by half-FoV so off-screen direction stays continuous across +/-90
        // deg and points horizontally around (never down at the ground) when an object sits directly behind the user.
        // Scale the horizontal angle by cos(verticalAngle) so the azimuth pole vanishes smoothly near zenith/nadir.
        val horizontalDistance = hypot(cameraPoint.x, cameraPoint.z)
        val safeX = if (abs(cameraPoint.x) < ZERO_EPSILON) 0f else cameraPoint.x
        val horizontalAngle = atan2(safeX, -cameraPoint.z) * (horizontalDistance / distance)
        val verticalAngle = atan2(cameraPoint.y, horizontalDistance)
        val dirX = horizontalAngle / halfFov.horizontal.value
        val dirY = verticalAngle / halfFov.vertical.value
        val maxAxis = max(abs(dirX), abs(dirY))
        if (maxAxis < ZERO_EPSILON) return null

        val edgeNdcX = (dirX / maxAxis).coerceIn(-1f, 1f)
        val edgeNdcY = (dirY / maxAxis).coerceIn(-1f, 1f)
        val distanceMeters =
            if (obj.anchorKind == AnchorKind.GROUND_6DOF) distance.roundToInt().takeIf { it > 0 } else null
        return Candidate(
            name = obj.assetId.displayName,
            screenX = (edgeNdcX + 1f) * 0.5f,
            screenY = (1f - edgeNdcY) * 0.5f,
            angleDegrees = Radians(atan2(-dirY, dirX)).toDegrees().value,
            distance = distance,
            distanceMeters = distanceMeters,
            isSelected = obj.id == snapshot.selectedObjectId,
        )
    }

    private fun cluster(candidates: List<Candidate>): List<OffScreenIndicator> {
        val groups = mutableListOf<Group>()
        for (candidate in candidates) {
            val match =
                groups.firstOrNull { group ->
                    hypot(group.lead.screenX - candidate.screenX, group.lead.screenY - candidate.screenY) <=
                        CLUSTER_DISTANCE
                }
            if (match != null) {
                match.count++
            } else if (groups.size < MAX_INDICATORS) {
                groups += Group(candidate)
            }
        }
        return groups.map { group ->
            val lead = group.lead
            OffScreenIndicator(
                label = formatLabel(lead.name, group.count, lead.distanceMeters),
                count = group.count,
                screenX = lead.screenX,
                screenY = lead.screenY,
                angleDegrees = lead.angleDegrees,
                distanceMeters = lead.distanceMeters,
                isSelected = lead.isSelected,
            )
        }
    }

    private fun formatLabel(
        name: String,
        count: Int,
        distanceMeters: Int?,
    ): String =
        when {
            count > 1 -> "$name +${count - 1}"
            distanceMeters != null -> "$name · $distanceMeters m"
            else -> name
        }

    private class Candidate(
        val name: String,
        val screenX: Float,
        val screenY: Float,
        val angleDegrees: Float,
        val distance: Float,
        val distanceMeters: Int?,
        val isSelected: Boolean,
    )

    private class Group(val lead: Candidate) {
        var count: Int = 1
    }
}
