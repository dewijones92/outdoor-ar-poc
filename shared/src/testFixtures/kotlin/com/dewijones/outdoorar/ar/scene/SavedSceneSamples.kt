package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters

object SavedSceneSamples {
    data class Sample(
        val writtenBy: String,
        val json: String,
        val scene: ArScene,
    )

    private val BEFORE_SPOTS_WERE_SAVED =
        Sample(
            writtenBy = "the first versions, which knew a place but no north",
            json =
                """
                {
                  "id": "scene_first",
                  "name": "First garden",
                  "latitude": 52.1234567,
                  "longitude": -3.7654321,
                  "calibrationHeadingDeg": 12.500,
                  "createdAtEpochMs": 1000,
                  "updatedAtEpochMs": 2000,
                  "objects": [
                    {
                      "objId": "obj_cube",
                      "assetId": "METER_CUBE",
                      "x": 0.0000,
                      "y": -1.5000,
                      "z": -4.0000,
                      "yawDeg": 0.000,
                      "scale": 1.000,
                      "anchorKind": "GROUND_6DOF"
                    }
                  ]
                }
                """.trimIndent() + "\n",
            scene =
                ArScene(
                    id = SceneId("scene_first"),
                    name = "First garden",
                    origin = GeoOrigin(Latitude.clamped(52.1234567), Longitude.clamped(-3.7654321)),
                    calibrationHeading = Degrees(12.5f),
                    createdAtEpochMs = 1_000L,
                    updatedAtEpochMs = 2_000L,
                    objects =
                        listOf(
                            PlacedObject(
                                id = PlacedObjectId("obj_cube"),
                                assetId = AssetId.METER_CUBE,
                                position = SceneOffsetMeters(x = 0f, y = -1.5f, z = -4f),
                            ),
                        ),
                ),
        )

    private val BEFORE_THE_FORT =
        Sample(
            writtenBy = "the version of December 2026",
            json =
                """
                {
                  "id": "scene_newest",
                  "name": "The \"old\" fort \\ garden",
                  "latitude": 52.1234567,
                  "longitude": -3.7654321,
                  "altitudeMeters": 81.50,
                  "accuracyMeters": 4.25,
                  "sceneNorthDeg": -123.500,
                  "calibrationHeadingDeg": 15.250,
                  "createdAtEpochMs": 1767225600000,
                  "updatedAtEpochMs": 1767225660000,
                  "objects": [
                    {
                      "objId": "obj_gate",
                      "assetId": "FORT_GATEHOUSE",
                      "x": 1.2500,
                      "y": -1.5000,
                      "z": -4.1250,
                      "yawDeg": 90.500,
                      "scale": 1.500,
                      "anchorKind": "GROUND_6DOF"
                    },
                    {
                      "objId": "obj_bird",
                      "assetId": "BIRD",
                      "x": -3.0000,
                      "y": 2.7500,
                      "z": -8.0000,
                      "yawDeg": -45.000,
                      "scale": 0.500,
                      "anchorKind": "SKY_DOME_3DOF"
                    }
                  ]
                }
                """.trimIndent() + "\n",
            scene =
                ArScene(
                    id = SceneId("scene_newest"),
                    name = "The \"old\" fort \\ garden",
                    origin =
                        GeoOrigin(
                            latitude = Latitude.clamped(52.1234567),
                            longitude = Longitude.clamped(-3.7654321),
                            altitudeMeters = Meters(81.5f),
                            accuracyMeters = PositiveMeters.require(4.25f),
                        ),
                    sceneNorth = Degrees(-123.5f),
                    calibrationHeading = Degrees(15.25f),
                    createdAtEpochMs = 1_767_225_600_000L,
                    updatedAtEpochMs = 1_767_225_660_000L,
                    objects =
                        listOf(
                            PlacedObject(
                                id = PlacedObjectId("obj_gate"),
                                assetId = AssetId.FORT_GATEHOUSE,
                                position = SceneOffsetMeters(x = 1.25f, y = -1.5f, z = -4.125f),
                                yaw = Degrees(90.5f),
                                scale = PositiveScale.clamped(1.5f),
                            ),
                            PlacedObject(
                                id = PlacedObjectId("obj_bird"),
                                assetId = AssetId.BIRD,
                                position = SceneOffsetMeters(x = -3f, y = 2.75f, z = -8f),
                                yaw = Degrees(-45f),
                                scale = PositiveScale.clamped(0.5f),
                            ),
                        ),
                ),
        )

    val NEWEST =
        Sample(
            writtenBy = "the version that brought the small Roman fort",
            json =
                """
                {
                  "id": "scene_fort",
                  "name": "A fort to walk through",
                  "latitude": 52.1234567,
                  "longitude": -3.7654321,
                  "accuracyMeters": 4.25,
                  "sceneNorthDeg": 30.000,
                  "calibrationHeadingDeg": 0.000,
                  "createdAtEpochMs": 1767225600000,
                  "updatedAtEpochMs": 1767225660000,
                  "objects": [
                    {
                      "objId": "obj_fort",
                      "assetId": "SMALL_ROMAN_FORT",
                      "x": 3.5000,
                      "y": -1.2000,
                      "z": -23.2500,
                      "yawDeg": -12.500,
                      "scale": 1.000,
                      "anchorKind": "GROUND_6DOF"
                    }
                  ]
                }
                """.trimIndent() + "\n",
            scene =
                ArScene(
                    id = SceneId("scene_fort"),
                    name = "A fort to walk through",
                    origin =
                        GeoOrigin(
                            latitude = Latitude.clamped(52.1234567),
                            longitude = Longitude.clamped(-3.7654321),
                            accuracyMeters = PositiveMeters.require(4.25f),
                        ),
                    sceneNorth = Degrees(30f),
                    createdAtEpochMs = 1_767_225_600_000L,
                    updatedAtEpochMs = 1_767_225_660_000L,
                    objects =
                        listOf(
                            PlacedObject(
                                id = PlacedObjectId("obj_fort"),
                                assetId = AssetId.SMALL_ROMAN_FORT,
                                position = SceneOffsetMeters(x = 3.5f, y = -1.2f, z = -23.25f),
                                yaw = Degrees(-12.5f),
                            ),
                        ),
                ),
        )

    val ALL = listOf(BEFORE_SPOTS_WERE_SAVED, BEFORE_THE_FORT, NEWEST)
}
