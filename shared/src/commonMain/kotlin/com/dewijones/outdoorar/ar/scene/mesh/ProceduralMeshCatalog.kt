package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.AssetId

interface AssetMeshProvider {
    fun meshFor(assetId: AssetId): MeshData
}

object ProceduralMeshCatalog : AssetMeshProvider {
    private val builders: Map<AssetId, () -> MeshData> =
        mapOf(
            AssetId.CAT to ::buildCatMesh,
            AssetId.DOG to ::buildDogMesh,
            AssetId.BIRD to ::buildBirdMesh,
            AssetId.HORSE to ::buildHorseMesh,
            AssetId.SHEEP to ::buildSheepMesh,
            AssetId.CROW to ::buildCrowMesh,
            AssetId.FISH to ::buildFishMesh,
            AssetId.WATCHTOWER to ::buildWatchtowerMesh,
            AssetId.PALISADE_WALL to ::buildPalisadeWallMesh,
            AssetId.FORT_GATEHOUSE to ::buildFortGatehouseMesh,
            AssetId.ROMAN_TENT to ::buildRomanTentMesh,
            AssetId.CAMPFIRE to ::buildCampfireMesh,
            AssetId.ROMAN_STANDARD to ::buildRomanStandardMesh,
            AssetId.STONE_CAIRN to ::buildStoneCairnMesh,
            AssetId.STONE_ARCHWAY to ::buildStoneArchwayMesh,
            AssetId.ROMAN_WELL to ::buildRomanWellMesh,
            AssetId.SMALL_ROMAN_FORT to ::buildSmallRomanFortMesh,
            AssetId.OAK_TREE to ::buildOakTreeMesh,
            AssetId.LAUREL_BUSH to ::buildLaurelBushMesh,
            AssetId.FENCE_POST to ::buildFencePostMesh,
            AssetId.GARDEN_BENCH to ::buildGardenBenchMesh,
            AssetId.LANTERN_POST to ::buildLanternPostMesh,
            AssetId.WOODEN_CRATE to ::buildWoodenCrateMesh,
            AssetId.BARREL to ::buildBarrelMesh,
            AssetId.SIGNPOST to ::buildSignpostMesh,
            AssetId.METER_CUBE to ::buildMeterCubeMesh,
            AssetId.BULLSEYE_TARGET to ::buildBullseyeTargetMesh,
            AssetId.DISTANCE_POLE to ::buildDistancePoleMesh,
            AssetId.AXIS_GIZMO to ::buildAxisGizmoMesh,
            AssetId.TRAFFIC_CONE to ::buildTrafficConeMesh,
            AssetId.STONE_PILLAR to ::buildStonePillarMesh,
            AssetId.FLOATING_RING to ::buildFloatingRingMesh,
            AssetId.CALIBRATION_MAT to ::buildCalibrationMatMesh,
        )

    private val cache: Map<AssetId, Lazy<MeshData>> =
        AssetId.entries.associateWith { assetId ->
            lazy {
                val builder = requireNotNull(builders[assetId]) { "Missing procedural mesh for ${assetId.name}" }
                builder()
            }
        }

    override fun meshFor(assetId: AssetId): MeshData = cache.getValue(assetId).value

    fun buildSelectionRingMesh(): MeshData =
        MeshBuilder().apply {
            addRing(
                center = Vec3(0f, 0.025f, 0f),
                innerRadius = 0.85f,
                outerRadius = 1.02f,
                thickness = 0.03f,
                color = Surface(0.98f, 0.82f, 0.18f),
                segments = 20,
            )
        }.build()
}
