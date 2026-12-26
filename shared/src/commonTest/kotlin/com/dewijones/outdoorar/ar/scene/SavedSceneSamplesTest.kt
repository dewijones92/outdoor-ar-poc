package com.dewijones.outdoorar.ar.scene

import kotlin.test.Test
import kotlin.test.assertEquals

class SavedSceneSamplesTest {
    @Test
    fun sceneFilesOfEveryEarlierVersionStillOpen() {
        for (sample in SavedSceneSamples.ALL) {
            assertEquals(sample.scene, SceneJsonCodec.parseJson(sample.json), "Written by ${sample.writtenBy}")
        }
    }

    @Test
    fun theSceneFileIsStillWrittenTheSameWay() {
        assertEquals(
            SavedSceneSamples.NEWEST.json,
            SceneJsonCodec.toJson(SavedSceneSamples.NEWEST.scene),
            "The scene file changed. If that is on purpose, add a new sample and keep this one: " +
                "docs/testing-pyramid.md says how",
        )
    }
}
