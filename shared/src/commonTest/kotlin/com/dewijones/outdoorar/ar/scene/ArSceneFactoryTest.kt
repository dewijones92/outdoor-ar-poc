package com.dewijones.outdoorar.ar.scene

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ArSceneFactoryTest {
    @Test
    fun aNewSceneHasATrimmedNameAFreshIdAndNoObjects() {
        val scene = ArScene.create(name = "  Garden  ", nowEpochMs = 5_000L)

        assertEquals("Garden", scene.name)
        assertTrue(Regex("scene_[0-9a-f]{8}").matches(scene.id.value), "Bad id ${scene.id}")
        assertEquals(5_000L, scene.createdAtEpochMs)
        assertEquals(5_000L, scene.updatedAtEpochMs)
        assertEquals(emptyList(), scene.objects)
        assertEquals(null, scene.anchor)
    }

    @Test
    fun aBlankNameBecomesUntitled() {
        assertEquals(ArScene.UNTITLED_NAME, ArScene.create(name = "   ", nowEpochMs = 0L).name)
    }

    @Test
    fun renamingTrimsTheNameKeepsTheOldOneWhenBlankAndStampsTheTime() {
        val original = ArScene.create(name = "Fort", nowEpochMs = 1_000L)

        val renamed = original.renamed("  Keep  ", nowEpochMs = 4_000L)
        assertEquals("Keep", renamed.name)
        assertEquals(original.id, renamed.id)
        assertEquals(1_000L, renamed.createdAtEpochMs)
        assertEquals(4_000L, renamed.updatedAtEpochMs)

        val blank = original.renamed("   ", nowEpochMs = 5_000L)
        assertEquals("Fort", blank.name)
        assertEquals(5_000L, blank.updatedAtEpochMs)
    }

    @Test
    fun aDuplicateGetsNewIdsForTheSceneAndEveryObject() {
        val original =
            ArScene.create(name = "Fort", nowEpochMs = 1_000L).copy(
                objects = listOf(PlacedObject(id = PlacedObjectId("obj_1"), assetId = AssetId.WATCHTOWER)),
            )

        val copy = original.duplicated(nowEpochMs = 9_000L)

        assertEquals("Fort Copy", copy.name)
        assertNotEquals(original.id, copy.id)
        assertNotEquals(original.objects.single().id, copy.objects.single().id)
        assertEquals(AssetId.WATCHTOWER, copy.objects.single().assetId)
        assertEquals(9_000L, copy.createdAtEpochMs)
    }
}
