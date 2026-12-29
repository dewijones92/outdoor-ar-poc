package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.PictureLens
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneOffsetMeters
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OffScreenIndicatorsTest {
    private val portraitCamera = cameraFor(PixelSize(414, 896))
    private val landscapeCamera = cameraFor(PixelSize(896, 414))

    @Test
    fun emptySceneAndInViewObjectsProduceNoIndicators() {
        assertTrue(OffScreenIndicators.compute(SceneRenderSnapshot(), portraitCamera).isEmpty())

        val ahead = placed(AssetId.METER_CUBE, x = 0f, y = -0.5f, z = -4f)
        assertTrue(OffScreenIndicators.compute(SceneRenderSnapshot(objects = listOf(ahead)), portraitCamera).isEmpty())
    }

    @Test
    fun objectsToLeftRightAboveAndBelowProjectToMatchingScreenEdges() {
        val right =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.METER_CUBE, x = 5f, y = -0.5f, z = -1f)), portraitCamera)
                .single()
        assertEquals(1f, right.screenX, 1e-3f)
        assertEquals(0f, right.angleDegrees, 5f)
        assertTrue(right.label.startsWith("Meter Cube"))

        val left =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.WATCHTOWER, x = -5f, y = -1.5f, z = -1f)), portraitCamera)
                .single()
        assertEquals(0f, left.screenX, 1e-3f)
        assertEquals(180f, abs(left.angleDegrees), 5f)

        val above =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.BIRD, x = 0f, y = 10f, z = -3f)), portraitCamera)
                .single()
        assertEquals(0f, above.screenY, 1e-3f)
        assertEquals(0.5f, above.screenX, 1e-3f)
        assertEquals(-90f, above.angleDegrees, 5f)
        assertNull(above.distanceMeters)
        assertEquals("Bird", above.label)

        val below =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.TRAFFIC_CONE, x = 0f, y = -8f, z = -2f)), portraitCamera)
                .single()
        assertEquals(1f, below.screenY, 1e-3f)
        assertEquals(0.5f, below.screenX, 1e-3f)
        assertEquals(90f, below.angleDegrees, 5f)
    }

    @Test
    fun overheadAndUnderfootObjectsStayOnTopAndBottomEdgesAcrossZenithAndNadir() {
        val directlyOverhead =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.BIRD, x = 0f, y = 10f, z = 0f)), portraitCamera)
                .single()
        assertEquals(0f, directlyOverhead.screenY, 1e-3f)
        assertEquals(0.5f, directlyOverhead.screenX, 1e-3f)
        assertEquals(-90f, directlyOverhead.angleDegrees, 5f)

        val justPastZenith =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.BIRD, x = 0f, y = 10f, z = 0.2f)), portraitCamera)
                .single()
        assertEquals(0f, justPastZenith.screenY, 1e-3f)
        assertTrue(justPastZenith.screenX in 0.45f..0.6f, "expected top-center, got x=${justPastZenith.screenX}")
        assertEquals(-90f, justPastZenith.angleDegrees, 10f)

        val justPastNadir =
            OffScreenIndicators
                .compute(snapshotOf(placed(AssetId.TRAFFIC_CONE, x = 0f, y = -8f, z = 0.2f)), portraitCamera)
                .single()
        assertEquals(1f, justPastNadir.screenY, 1e-3f)
        assertTrue(justPastNadir.screenX in 0.45f..0.6f, "expected bottom-center, got x=${justPastNadir.screenX}")
        assertEquals(90f, justPastNadir.angleDegrees, 10f)
    }

    @Test
    fun objectDirectlyBehindPointsHorizontallyToTurnAroundEvenWhenBelowEyeLevel() {
        val behindLevel = placed(AssetId.METER_CUBE, x = 0f, y = -0.5f, z = 5f)
        val levelIndicator = OffScreenIndicators.compute(snapshotOf(behindLevel), portraitCamera).single()
        assertEquals(1f, levelIndicator.screenX, 1e-3f)
        assertEquals(0f, levelIndicator.angleDegrees, 5f)

        val behindBelow = placed(AssetId.METER_CUBE, x = 0f, y = -1.5f, z = 5f)
        val belowIndicator = OffScreenIndicators.compute(snapshotOf(behindBelow), portraitCamera).single()
        assertEquals(1f, belowIndicator.screenX, 1e-3f)
        assertTrue(belowIndicator.screenY in 0.4f..0.75f, "expected right edge, got y=${belowIndicator.screenY}")
    }

    @Test
    fun behindLeftAndBehindRightStayOnCorrectSidesWithoutFlipping() {
        val behindRight = placed(AssetId.ROMAN_TENT, x = 2f, y = -1f, z = 4f)
        val rightIndicator = OffScreenIndicators.compute(snapshotOf(behindRight), portraitCamera).single()
        assertEquals(1f, rightIndicator.screenX, 1e-3f)
        assertTrue(abs(rightIndicator.angleDegrees) < 45f, "angle was ${rightIndicator.angleDegrees}")

        val behindLeft = placed(AssetId.ROMAN_TENT, x = -2f, y = -1f, z = 4f)
        val leftIndicator = OffScreenIndicators.compute(snapshotOf(behindLeft), portraitCamera).single()
        assertEquals(0f, leftIndicator.screenX, 1e-3f)
        assertTrue(abs(leftIndicator.angleDegrees) > 135f, "angle was ${leftIndicator.angleDegrees}")
    }

    @Test
    fun standingInsideAnEnterableFortProducesNoOffScreenIndicator() {
        val fort = placed(AssetId.SMALL_ROMAN_FORT, x = 0f, y = -1.2f, z = 2f)
        assertTrue(OffScreenIndicators.compute(snapshotOf(fort), portraitCamera).isEmpty())
    }

    @Test
    fun nearbyOffScreenObjectsClusterWithSelectedPriorityAndOppositeSidesStaySeparate() {
        val nearRight = placed(AssetId.METER_CUBE, x = 5f, y = -0.5f, z = -1f, id = "obj_near")
        val selectedRight = placed(AssetId.WATCHTOWER, x = 8f, y = -1.5f, z = -1.5f, id = "obj_sel")
        val farLeft = placed(AssetId.ROMAN_TENT, x = -6f, y = -1f, z = -1f, id = "obj_left")
        val snapshot =
            SceneRenderSnapshot(
                objects = listOf(nearRight, selectedRight, farLeft),
                selectedObjectId = selectedRight.id,
            )

        val indicators = OffScreenIndicators.compute(snapshot, portraitCamera)

        assertEquals(2, indicators.size)
        val first = indicators[0]
        assertTrue(first.isSelected)
        assertEquals(2, first.count)
        assertEquals("Watchtower +1", first.label)
        assertEquals(1f, first.screenX, 1e-3f)

        val second = indicators[1]
        assertFalse(second.isSelected)
        assertEquals(1, second.count)
        assertEquals(0f, second.screenX, 1e-3f)
    }

    @Test
    fun portraitAndLandscapeRespectActualFieldOfView() {
        // 28 deg right of center is outside a portrait camera (~40 deg hFoV) but inside landscape (~66 deg hFoV).
        val target = placed(AssetId.METER_CUBE, x = 2.66f, y = -0.5f, z = -5f)

        assertEquals(1, OffScreenIndicators.compute(snapshotOf(target), portraitCamera).size)
        assertTrue(OffScreenIndicators.compute(snapshotOf(target), landscapeCamera).isEmpty())
    }

    private fun snapshotOf(obj: PlacedObject): SceneRenderSnapshot = SceneRenderSnapshot(objects = listOf(obj))

    private fun placed(
        assetId: AssetId,
        x: Float,
        y: Float,
        z: Float,
        id: String = "obj_${assetId.name.lowercase()}",
    ): PlacedObject =
        PlacedObject(
            id = PlacedObjectId(id),
            assetId = assetId,
            position = SceneOffsetMeters(x = x, y = y, z = z),
            anchorKind = assetId.defaultAnchorKind,
        )

    private fun cameraFor(viewport: PixelSize): ViewportCamera {
        val view = RotationMath.toOpenGlViewMatrix(DisplayAlignedRotation(UnitQuaternion.IDENTITY))
        val projection = PictureLens.projection(LongSideFov.PIXEL_7, picture = null, viewport = viewport)
        return ViewportCamera(projection = projection, worldView = view, skyView = view)
    }
}
