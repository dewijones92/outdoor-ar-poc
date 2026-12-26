package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.PreciseRadians
import com.dewijones.outdoorar.ar.math.Vec3
import kotlin.jvm.JvmInline
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@JvmInline
value class SceneId(val value: String) {
    init {
        require(value.isNotBlank()) { "SceneId must not be blank" }
    }

    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun random(): SceneId = SceneId("scene_${Uuid.random().toString().take(8)}")
    }
}

@JvmInline
value class PlacedObjectId(val value: String) {
    init {
        require(value.isNotBlank()) { "PlacedObjectId must not be blank" }
    }

    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun random(): PlacedObjectId = PlacedObjectId("obj_${Uuid.random().toString().take(8)}")
    }
}

@JvmInline
value class Latitude private constructor(val value: Double) {
    val degrees: PreciseDegrees
        get() = PreciseDegrees(value)

    companion object {
        fun ofOrNull(value: Double): Latitude? = if (value.isFinite() && value in -90.0..90.0) Latitude(value) else null

        fun clamped(value: Double): Latitude = Latitude(if (value.isFinite()) value.coerceIn(-90.0, 90.0) else 0.0)
    }
}

@JvmInline
value class Longitude private constructor(val value: Double) {
    val degrees: PreciseDegrees
        get() = PreciseDegrees(value)

    companion object {
        fun ofOrNull(value: Double): Longitude? =
            if (value.isFinite() && value in -180.0..180.0) Longitude(value) else null

        fun clamped(value: Double): Longitude = Longitude(if (value.isFinite()) value.coerceIn(-180.0, 180.0) else 0.0)
    }
}

@JvmInline
value class PositiveScale private constructor(val value: Float) {
    companion object {
        const val MIN = 0.1f
        const val MAX = 10.0f
        val ONE = PositiveScale(1.0f)

        fun clamped(value: Float): PositiveScale =
            PositiveScale(if (value.isFinite()) value.coerceIn(MIN, MAX) else 1.0f)

        fun ofOrNull(value: Float): PositiveScale? =
            if (value.isFinite() && value in MIN..MAX) PositiveScale(value) else null
    }
}

data class GeoOrigin(
    val latitude: Latitude,
    val longitude: Longitude,
    val altitudeMeters: Meters? = null,
    val accuracyMeters: PositiveMeters? = null,
) {
    fun distanceTo(other: GeoOrigin): Meters {
        val lat1 = latitude.degrees.toRadians().value
        val lat2 = other.latitude.degrees.toRadians().value
        val dLat = (other.latitude.degrees - latitude.degrees).toRadians().value
        val dLon = (other.longitude.degrees - longitude.degrees).toRadians().value
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return Meters((EARTH_RADIUS_METERS * c).toFloat())
    }

    fun offsetTo(other: GeoOrigin): GeoOffset {
        val middleLatitude = ((latitude.degrees + other.latitude.degrees) / 2.0).toRadians().value
        val eastRadians = wrapped(other.longitude.degrees - longitude.degrees).toRadians().value
        val northRadians = (other.latitude.degrees - latitude.degrees).toRadians().value
        return GeoOffset(
            east = Meters((EARTH_RADIUS_METERS * eastRadians * cos(middleLatitude)).toFloat()),
            north = Meters((EARTH_RADIUS_METERS * northRadians).toFloat()),
        )
    }

    fun displacedBy(offset: GeoOffset): GeoOrigin {
        val newLatitude = latitude.degrees + PreciseRadians(offset.north.value / EARTH_RADIUS_METERS).toDegrees()
        val middleLatitude = ((latitude.degrees + newLatitude) / 2.0).toRadians().value
        val east = PreciseRadians(offset.east.value / (EARTH_RADIUS_METERS * cos(middleLatitude))).toDegrees()
        return GeoOrigin(
            latitude = Latitude.clamped(newLatitude.value),
            longitude = Longitude.clamped(wrapped(longitude.degrees + east).value),
            accuracyMeters = accuracyMeters,
        )
    }

    private fun wrapped(degrees: PreciseDegrees): PreciseDegrees =
        PreciseDegrees((degrees.value + 540.0).mod(360.0) - 180.0)

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0
    }
}

data class GeoAnchor(
    val origin: GeoOrigin,
    val sceneNorth: Degrees,
)

enum class AssetCategory(val displayName: String) {
    ANIMALS("Animals"),
    ROMAN_FORT("Roman Fort"),
    GARDEN("Garden"),
    CALIBRATION("Calibration"),
}

enum class AssetId(
    val displayName: String,
    val category: AssetCategory,
    val defaultAnchorKind: AnchorKind = AnchorKind.GROUND_6DOF,
) {
    CAT("Cat", AssetCategory.ANIMALS),
    DOG("Dog", AssetCategory.ANIMALS),
    BIRD("Bird", AssetCategory.ANIMALS, AnchorKind.SKY_DOME_3DOF),
    HORSE("Horse", AssetCategory.ANIMALS),
    SHEEP("Sheep", AssetCategory.ANIMALS),
    CROW("Crow", AssetCategory.ANIMALS, AnchorKind.SKY_DOME_3DOF),
    FISH("Fish", AssetCategory.ANIMALS),

    WATCHTOWER("Watchtower", AssetCategory.ROMAN_FORT),
    PALISADE_WALL("Palisade Wall", AssetCategory.ROMAN_FORT),
    FORT_GATEHOUSE("Fort Gatehouse", AssetCategory.ROMAN_FORT),
    ROMAN_TENT("Roman Tent", AssetCategory.ROMAN_FORT),
    CAMPFIRE("Campfire", AssetCategory.ROMAN_FORT),
    ROMAN_STANDARD("Roman Standard", AssetCategory.ROMAN_FORT),
    STONE_CAIRN("Stone Cairn", AssetCategory.ROMAN_FORT),
    STONE_ARCHWAY("Stone Archway", AssetCategory.ROMAN_FORT),
    ROMAN_WELL("Roman Well", AssetCategory.ROMAN_FORT),
    SMALL_ROMAN_FORT("Small Roman fort", AssetCategory.ROMAN_FORT),

    OAK_TREE("Oak Tree", AssetCategory.GARDEN),
    LAUREL_BUSH("Laurel Bush", AssetCategory.GARDEN),
    FENCE_POST("Fence Post", AssetCategory.GARDEN),
    GARDEN_BENCH("Garden Bench", AssetCategory.GARDEN),
    LANTERN_POST("Lantern Post", AssetCategory.GARDEN),
    WOODEN_CRATE("Wooden Crate", AssetCategory.GARDEN),
    BARREL("Barrel", AssetCategory.GARDEN),
    SIGNPOST("Signpost", AssetCategory.GARDEN),

    METER_CUBE("Meter Cube", AssetCategory.CALIBRATION),
    BULLSEYE_TARGET("Bullseye Target", AssetCategory.CALIBRATION),
    DISTANCE_POLE("Distance Pole", AssetCategory.CALIBRATION),
    AXIS_GIZMO("Axis Gizmo", AssetCategory.CALIBRATION),
    TRAFFIC_CONE("Traffic Cone", AssetCategory.CALIBRATION),
    STONE_PILLAR("Stone Pillar", AssetCategory.CALIBRATION),
    FLOATING_RING("Floating Ring", AssetCategory.CALIBRATION, AnchorKind.SKY_DOME_3DOF),
    CALIBRATION_MAT("Calibration Mat", AssetCategory.CALIBRATION),
    ;

    companion object {
        fun byCategory(category: AssetCategory): List<AssetId> = entries.filter { it.category == category }

        fun fromNameOrDefault(name: String): AssetId = entries.firstOrNull { it.name == name } ?: METER_CUBE
    }
}

enum class AnchorKind(val displayName: String) {
    GROUND_6DOF("Ground 6DoF"),
    SKY_DOME_3DOF("Sky 3DoF"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): AnchorKind = entries.firstOrNull { it.name == name } ?: GROUND_6DOF
    }
}

data class SceneOffsetMeters(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = -3f,
) {
    fun toVec3(): Vec3 = Vec3(x, y, z)

    fun translated(
        dx: Float = 0f,
        dy: Float = 0f,
        dz: Float = 0f,
    ): SceneOffsetMeters = SceneOffsetMeters(x + dx, y + dy, z + dz)
}

data class PlacedObject(
    val id: PlacedObjectId,
    val assetId: AssetId,
    val position: SceneOffsetMeters = SceneOffsetMeters(),
    val yaw: Degrees = Degrees.ZERO,
    val scale: PositiveScale = PositiveScale.ONE,
    val anchorKind: AnchorKind = assetId.defaultAnchorKind,
)

data class ArScene(
    val id: SceneId,
    val name: String,
    val origin: GeoOrigin? = null,
    val sceneNorth: Degrees? = null,
    val calibrationHeading: Degrees = Degrees.ZERO,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val objects: List<PlacedObject> = emptyList(),
) {
    val anchor: GeoAnchor?
        get() = if (origin != null && sceneNorth != null) GeoAnchor(origin, sceneNorth) else null

    fun renamed(
        newName: String,
        nowEpochMs: Long,
    ): ArScene = copy(name = newName.trim().ifEmpty { name }, updatedAtEpochMs = nowEpochMs)

    fun duplicated(nowEpochMs: Long): ArScene =
        copy(
            id = SceneId.random(),
            name = "$name Copy",
            createdAtEpochMs = nowEpochMs,
            updatedAtEpochMs = nowEpochMs,
            objects = objects.map { obj -> obj.copy(id = PlacedObjectId.random()) },
        )

    companion object {
        const val UNTITLED_NAME = "Untitled Scene"

        fun create(
            name: String,
            nowEpochMs: Long,
            origin: GeoOrigin? = null,
        ): ArScene =
            ArScene(
                id = SceneId.random(),
                name = name.trim().ifEmpty { UNTITLED_NAME },
                origin = origin,
                calibrationHeading = Degrees.ZERO,
                createdAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
                objects = emptyList(),
            )
    }
}
