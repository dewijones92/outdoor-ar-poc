package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.UnitVec3
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneRayPickerTest {
    @Test
    fun picksNearestObjectAlongCameraRayAndReturnsNullOnMiss() {
        val nearCrate =
            PlacedObject(
                id = PlacedObjectId("near"),
                assetId = AssetId.WOODEN_CRATE,
                position = SceneOffsetMeters(0f, 0f, -3f),
            )
        val farTower =
            PlacedObject(
                id = PlacedObjectId("far"),
                assetId = AssetId.WATCHTOWER,
                position = SceneOffsetMeters(0f, 0f, -9f),
            )
        val forwardRay = CameraRay(origin = Vec3(0f, 0.4f, 0f), direction = UnitVec3.FORWARD_NEG_Z)
        val hit = SceneRayPicker.pickObject(forwardRay, listOf(farTower, nearCrate))
        assertEquals(PlacedObjectId("near"), hit)

        val sideRay = CameraRay(origin = Vec3(0f, 0.4f, 0f), direction = UnitVec3.UNIT_X)
        assertNull(SceneRayPicker.pickObject(sideRay, listOf(farTower, nearCrate)))
    }

    @Test
    fun respectsSceneCalibrationHeadingDuringRayPick() {
        val objectNorth =
            PlacedObject(
                id = PlacedObjectId("north"),
                assetId = AssetId.METER_CUBE,
                position = SceneOffsetMeters(0f, 0f, -4f),
            )
        // Rotating scene heading +90 deg maps local -Z (0, 0, -4) onto world +X (4, 0, 0).
        val eastRay = CameraRay(origin = Vec3(0f, 0.5f, 0f), direction = UnitVec3.UNIT_X)
        val hit =
            SceneRayPicker.pickObject(
                ray = eastRay,
                objects = listOf(objectNorth),
                calibrationHeading = Degrees(90f),
            )
        assertEquals(PlacedObjectId("north"), hit)
    }

    @Test
    fun computesGroundAndSkyPlacementInSceneLocalCoordinates() {
        val groundPos =
            SceneRayPicker.computePlacementPosition(
                cameraOrigin = Vec3(0f, 1.5f, 0f),
                cameraOrientation = DisplayAlignedRotation.IDENTITY,
                anchorKind = AnchorKind.GROUND_6DOF,
                defaultGroundDistanceMeters = 4.0f,
            )
        assertEquals(0f, groundPos.x, 1e-3f)
        assertEquals(0.3f, groundPos.y, 1e-3f)
        assertEquals(-4.0f, groundPos.z, 1e-3f)

        val skyPos =
            SceneRayPicker.computePlacementPosition(
                cameraOrigin = Vec3(0f, 1.5f, 0f),
                cameraOrientation = DisplayAlignedRotation.IDENTITY,
                anchorKind = AnchorKind.SKY_DOME_3DOF,
                defaultSkyDistanceMeters = 12.0f,
            )
        assertEquals(-12.0f, skyPos.z, 1e-3f)
        assertTrue(skyPos.y >= 1.5f)
    }
}
