package com.dewijones.outdoorar.ar.scene

import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.math.CameraRay
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.SkyDomeMath
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectPlacer
import com.dewijones.outdoorar.ar.scene.mesh.SceneRayPicker
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import kotlin.test.Test
import kotlin.test.assertEquals

class SceneObjectPlacerTest {
    private val camera = Vec3(3f, 0.2f, -5f)
    private val ground = GroundReference.Fixed(Meters(-1.2f))
    private val transform = SceneTransform(heading = Degrees(35f), shiftX = Meters(2f), shiftZ = Meters(-7f))

    @Test
    fun theGateOfTheFortStandsAtTheTappedPlaceAndFacesThePerson() {
        for (bearing in listOf(0f, 70f, -160f)) {
            val fort = placed(AssetId.SMALL_ROMAN_FORT, tapped(bearing, distance = 12f))

            assertClose(fromCamera(bearing, 12f), inWorld(fort, Vec3(0f, 0f, 14f)))
            assertClose(fromCamera(bearing, 13f), inWorld(fort, Vec3(0f, 0f, 13f)))
        }
    }

    @Test
    fun aTapCloserByLeavesRoomToSeeTheWholeGate() {
        val fort = placed(AssetId.SMALL_ROMAN_FORT, tapped(bearing = 20f, distance = 2f))

        assertClose(fromCamera(bearing = 20f, distance = 10f), inWorld(fort, Vec3(0f, 0f, 14f)))
    }

    @Test
    fun everythingElseStandsWhereItWasTapped() {
        val rays = tapped(bearing = 20f, distance = 2f)
        val cube = placed(AssetId.METER_CUBE, rays)

        assertEquals(
            SceneRayPicker.computePlacementPosition(rays, AnchorKind.GROUND_6DOF, transform, ground),
            cube.position,
        )
        assertEquals(Degrees.ZERO, cube.yaw)
        assertEquals(AnchorKind.SKY_DOME_3DOF, placed(AssetId.BIRD, rays).anchorKind)
    }

    @Test
    fun thePersonIsToldThatTheTapPlacesTheGate() {
        assertEquals(
            "Tap where you want the gate of the Small Roman fort. It needs about 30 m of space.",
            ScenePlacementText.whereToTap(AssetId.SMALL_ROMAN_FORT, ScenePlacement.NotAnchored()),
        )
    }

    private fun placed(
        assetId: AssetId,
        rays: ViewportRays,
    ): PlacedObject = SceneObjectPlacer.placed(PlacedObjectId("new"), assetId, rays, transform, ground)

    private fun tapped(
        bearing: Float,
        distance: Float,
    ): ViewportRays {
        val towards = requireNotNull((fromCamera(bearing, distance) - camera).toUnitOrNull())
        return ViewportRays(world = CameraRay(camera, towards), sky = CameraRay(Vec3.ZERO, towards))
    }

    private fun fromCamera(
        bearing: Float,
        distance: Float,
    ): Vec3 {
        val level = SkyDomeMath.azimuthElevationToUnitSphere(Degrees(bearing), Degrees.ZERO) * distance
        return Vec3(camera.x + level.x, -1.2f, camera.z + level.z)
    }

    private fun inWorld(
        placedObject: PlacedObject,
        point: Vec3,
    ): Vec3 =
        transform.toWorld(placedObject.position, placedObject.anchorKind) +
            point.turnedClockwise(transform.heading + placedObject.yaw)

    private fun assertClose(
        expected: Vec3,
        actual: Vec3,
    ) = assertEquals(0f, expected.distanceTo(actual), 1e-2f, "expected $expected but was $actual")
}
