package com.dewijones.outdoorar.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WebDiagnosticsTest {
    @Test
    fun aRecordingOfTheEngineHasFramesAndTheSceneIdButNotItsName() {
        val engine = WebEngine()
        engine.resume()
        val scene = engine.createScene("Secret garden", NOW)
        val diagnostics = WebDiagnostics("0.1.0", "abcdef0123", "2026-12-25T10:00:00Z")
        diagnostics.start(1_000.0)
        repeat(5) { index ->
            val atMs = 1_000.0 + index * 16.0
            engine.updateOrientationEuler(0.0, 90.0, 0.0, 0, atMs)
            diagnostics.eulerReading(0.0, 90.0, 0.0, atMs, atMs, 0, WebCompassReading(false, 12.0, 5.0))
            diagnostics.frame(engine, atMs)
        }

        val capture = assertNotNull(diagnostics.stop(1_100.0))

        val metadata = capture.metadataFile("It jumped", null).text
        assertTrue(metadata.contains(scene.id), metadata)
        assertTrue(metadata.contains("\"userNote\": \"It jumped\""), metadata)
        assertTrue(metadata.contains("\"frameCount\": 5"), metadata)
        assertFalse(metadata.contains("Secret garden"), metadata)
        val files = capture.dataFiles()
        assertEquals(listOf("telemetry.csv", "sensor_trace.json", "motion.csv", "events.jsonl"), files.map { it.name })
        assertEquals(6, files.first { it.name == "motion.csv" }.text.trim().lines().size)
        assertTrue(Regex("capture_[0-9]{8}_[0-9]{6}_abcdef0123[.]zip").matches(capture.fileName(NOW)))
    }

    @Test
    fun aRecordingCutOffByAReloadCanBeRestoredFromItsParts() {
        val engine = WebEngine()
        val diagnostics = WebDiagnostics("0.1.0", "abcdef0", "2026-12-25T10:00:00Z")
        diagnostics.fact("browser", "userAgent", "Test browser")
        diagnostics.start(0.0)
        diagnostics.frame(engine, 10.0)
        diagnostics.event(12.0, "button", "new-scene")
        val first = assertNotNull(diagnostics.nextPart(20.0))
        diagnostics.frame(engine, 30.0)
        val second = assertNotNull(diagnostics.nextPart(40.0))

        val restored = assertNotNull(restoreCapture(arrayOf(first, second), diagnostics.factList()))

        assertTrue(restored.metadataFile("", null).text.contains("\"frameCount\": 2"))
        assertTrue(restored.metadataFile("", null).text.contains("Test browser"))
        assertTrue(restored.dataFiles().last().text.contains("\"detail\": \"new-scene\""))
    }

    private companion object {
        const val NOW = 1_700_000_000_000.0
    }
}
