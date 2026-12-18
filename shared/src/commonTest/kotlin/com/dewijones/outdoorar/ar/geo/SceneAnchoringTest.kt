package com.dewijones.outdoorar.ar.geo

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.Radians
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.GeoAnchor
import com.dewijones.outdoorar.ar.scene.GeoOffset
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import com.dewijones.outdoorar.ar.scene.SceneTransform
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.atan2

class SceneAnchoringTest {
    private class World(
        val survey: WorldSurvey,
        val north: DrawnNorth,
    )

    private val tower =
        PlacedObject(
            id = PlacedObjectId("tower"),
            assetId = AssetId.WATCHTOWER,
            position = SceneOffsetMeters(2f, 0.3f, -6f),
            yaw = Degrees(40f),
        )
    private val bird =
        PlacedObject(
            id = PlacedObjectId("bird"),
            assetId = AssetId.BIRD,
            position = SceneOffsetMeters(-5f, 4f, -9f),
            yaw = Degrees(-70f),
        )
    private val scene =
        ArScene(
            id = SceneId("scene_1"),
            name = "Garden",
            calibrationHeading = Degrees(25f),
            objects = listOf(tower, bird),
        )
    private val createdIn =
        world(
            tracking = TrackingWorld.GYRO,
            trueNorth = 63f,
            yawNudge = 12f,
            phone = GeoFixture.HOME,
            camera = Vec3.ZERO,
        )

    @Test
    fun anObjectFiveMetresNorthOfThePhoneIsPlacedOnTheLeftOfAWorldThatFacesEast() {
        val anchor = GeoAnchor(origin = GeoFixture.fromHome(north = 5f), sceneNorth = Degrees.ZERO)
        val eastFacing =
            world(
                tracking = TrackingWorld.ARCORE,
                trueNorth = 90f,
                yawNudge = 0f,
                phone = GeoFixture.HOME,
                camera = Vec3(1f, 1.5f, 2f),
            )

        val transform = SceneAnchoring.place(anchor, eastFacing.survey, eastFacing.north)
        val atOrigin = transform.toWorld(SceneOffsetMeters(0f, 0.3f, 0f), tower.anchorKind)
        val oneMetreNorthOfOrigin = transform.toWorld(SceneOffsetMeters(0f, 0.3f, -1f), tower.anchorKind)

        assertVecEquals(Vec3(-4f, 0.3f, 2f), atOrigin)
        assertVecEquals(Vec3(-5f, 0.3f, 2f), oneMetreNorthOfOrigin)
    }

    @Test
    fun objectsReopenAtTheSameGeographicPointFacingTheSameWay() {
        val saved = SceneAnchoring.anchorAsDrawn(scene, SceneTransform(), createdIn.survey, createdIn.north).scene
        val reopenings =
            listOf(
                world(
                    tracking = TrackingWorld.GYRO,
                    trueNorth = -150f,
                    yawNudge = 0f,
                    phone = GeoFixture.fromHome(east = 30f, north = -12f),
                    camera = Vec3.ZERO,
                ),
                world(
                    tracking = TrackingWorld.GYRO,
                    trueNorth = 170f,
                    yawNudge = -35f,
                    phone = GeoFixture.fromHome(east = -8f, north = 40f),
                    camera = Vec3.ZERO,
                ),
                world(
                    tracking = TrackingWorld.ARCORE,
                    trueNorth = 100f,
                    yawNudge = 20f,
                    phone = GeoFixture.fromHome(east = 5f, north = 5f),
                    camera = Vec3(3f, 1.2f, -7f),
                ),
            )

        for (reopenedIn in reopenings) {
            val placed =
                SceneAnchoring.place(requireNotNull(saved.anchor), reopenedIn.survey, reopenedIn.north)
            val drawnThen = SceneTransform().turnedBy(scene.calibrationHeading)
            val drawnNow = placed.turnedBy(saved.calibrationHeading)

            val before = geoPoint(tower, drawnThen, createdIn)
            val after = geoPoint(saved.objects[0], drawnNow, reopenedIn)
            assertEquals(0f, before.distanceTo(after).value, 0.05f)
            assertEquals(
                0.3f,
                drawnNow.toWorld(saved.objects[0].position, tower.anchorKind).y,
                1e-4f,
            )

            assertSameAngle(
                trueFacing(tower, drawnThen, createdIn.north.ground),
                trueFacing(saved.objects[0], drawnNow, reopenedIn.north.ground),
            )
            assertSameAngle(
                trueSkyBearing(bird, drawnThen, createdIn),
                trueSkyBearing(saved.objects[1], drawnNow, reopenedIn),
            )
            assertSameAngle(
                trueFacing(bird, drawnThen, createdIn.north.sky),
                trueFacing(saved.objects[1], drawnNow, reopenedIn.north.sky),
            )
        }
    }

    @Test
    fun theSavedOriginIsWhereTheSceneStartsAndNotWhereThePhoneIs() {
        val walked =
            world(
                tracking = TrackingWorld.ARCORE,
                trueNorth = 90f,
                yawNudge = 0f,
                phone = GeoFixture.HOME,
                camera = Vec3(0f, 1.5f, -10f),
            )

        val anchored = SceneAnchoring.anchorAsDrawn(scene, SceneTransform(), walked.survey, walked.north)
        val offset = GeoFixture.HOME.offsetTo(anchored.origin)

        assertEquals(-10f, offset.east.value, 0.05f)
        assertEquals(0f, offset.north.value, 0.05f)
        assertEquals(90f, requireNotNull(anchored.scene.sceneNorth).value, 1e-3f)
    }

    @Test
    fun savingTheSpotKeepsEverythingWhereItIsDrawnNow() {
        val drawn =
            SceneTransform(
                heading = Degrees(-80f),
                shiftX = Meters(6f),
                shiftZ = Meters(-11f),
                skyTurn = Degrees(5f),
            )
        val world =
            world(
                tracking = TrackingWorld.ARCORE,
                trueNorth = -20f,
                yawNudge = 40f,
                phone = GeoFixture.HOME,
                camera = Vec3(2f, 1.4f, 1f),
            )

        val anchored = SceneAnchoring.anchorAsDrawn(scene, drawn, world.survey, world.north)
        val before = drawn.turnedBy(scene.calibrationHeading)
        val after = anchored.transform.turnedBy(anchored.scene.calibrationHeading)

        for ((old, new) in scene.objects.zip(anchored.scene.objects)) {
            assertVecEquals(
                before.toWorld(old.position, old.anchorKind),
                after.toWorld(new.position, new.anchorKind),
            )
            assertSameAngle(
                before.headingFor(old.anchorKind) + old.yaw,
                after.headingFor(new.anchorKind) + new.yaw,
            )
        }
        assertEquals(scene.calibrationHeading, anchored.scene.calibrationHeading)

        val reopened =
            SceneAnchoring.place(requireNotNull(anchored.scene.anchor), world.survey, world.north)
        assertSameAngle(anchored.transform.heading, reopened.heading)
        assertSameAngle(anchored.transform.skyTurn, reopened.skyTurn)
        assertEquals(anchored.transform.shiftX.value, reopened.shiftX.value, 0.02f)
        assertEquals(anchored.transform.shiftZ.value, reopened.shiftZ.value, 0.02f)
    }

    private fun world(
        tracking: TrackingWorld,
        trueNorth: Float,
        yawNudge: Float,
        phone: GeoOrigin,
        camera: Vec3,
    ): World =
        World(
            survey = GeoFixture.survey(phone = phone, cameraPosition = camera, trueNorth = Degrees(trueNorth)),
            north = DrawnNorth.from(Degrees(trueNorth), tracking, Degrees(yawNudge)),
        )

    private fun geoPoint(
        placedObject: PlacedObject,
        drawn: SceneTransform,
        world: World,
    ): GeoOrigin {
        val fromPhone = drawn.toWorld(placedObject.position, placedObject.anchorKind) - world.survey.cameraPosition
        return world.survey.phone.displacedBy(GeoOffset.fromWorld(fromPhone, world.north.ground))
    }

    private fun trueFacing(
        placedObject: PlacedObject,
        drawn: SceneTransform,
        worldNorth: Degrees,
    ): Degrees = drawn.headingFor(placedObject.anchorKind) + placedObject.yaw + worldNorth

    private fun trueSkyBearing(
        placedObject: PlacedObject,
        drawn: SceneTransform,
        world: World,
    ): Degrees {
        val direction = drawn.toWorld(placedObject.position, placedObject.anchorKind)
        return Radians(atan2(direction.x, -direction.z)).toDegrees() + world.north.sky
    }

    private fun assertSameAngle(
        expected: Degrees,
        actual: Degrees,
    ) {
        assertEquals("Expected $expected but was $actual", 0f, (expected - actual).normalizedSigned().value, 0.02f)
    }

    private fun assertVecEquals(
        expected: Vec3,
        actual: Vec3,
    ) {
        assertEquals("Expected $expected but was $actual", 0f, expected.distanceTo(actual), 0.02f)
    }
}
