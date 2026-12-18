package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.geo.GeoFixture
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScenePlacementTextTest {
    private val unsaved =
        ArScene.create(name = "Fort", nowEpochMs = 1_000L).copy(
            objects =
                listOf(
                    PlacedObject(id = PlacedObjectId("obj_1"), assetId = AssetId.WATCHTOWER),
                    PlacedObject(id = PlacedObjectId("obj_2"), assetId = AssetId.METER_CUBE),
                ),
        )
    private val saved = unsaved.copy(origin = GeoFixture.HOME, sceneNorth = Degrees.ZERO)

    @Test
    fun theSceneSummaryCountsObjectsAndSaysWhetherTheSpotIsSaved() {
        assertEquals("2 obj | no spot", ScenePlacementText.sceneSummary(unsaved, here = null))
        assertEquals("2 obj | spot saved", ScenePlacementText.sceneSummary(saved, here = null))
    }

    @Test
    fun theSceneSummaryGivesTheDistanceWhenThePhonePositionIsKnown() {
        assertEquals(
            "2 obj | 1.2 km",
            ScenePlacementText.sceneSummary(saved, here = GeoFixture.fromHome(north = 1_200f)),
        )
        assertEquals("no spot", ScenePlacementText.spotLabel(unsaved, here = GeoFixture.HOME))
    }

    @Test
    fun storageMessagesAreSentences() {
        listOf(
            SceneStorageText.NOT_SAVED,
            SceneStorageText.CHANGED_ELSEWHERE,
            SceneStorageText.DELETED_ELSEWHERE,
            SceneStorageText.START_FAILED,
        ).forEach { text ->
            assertTrue(text.first().isUpperCase() && text.endsWith("."), text)
        }
    }
}
