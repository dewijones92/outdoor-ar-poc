package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.Meters
import com.dewijones.outdoorar.ar.math.PositiveMeters
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import com.dewijones.outdoorar.ar.math.TrackingInput
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.scene.GeoOrigin
import com.dewijones.outdoorar.ar.scene.Latitude
import com.dewijones.outdoorar.ar.scene.Longitude
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiagnosticsRecorderTest {
    private val turned = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(30f), Degrees(10f))

    @Test
    fun theRollingBufferKeepsAboutTheLastMinuteAndNoMore() {
        val recorder = DiagnosticsRecorder()
        repeat(200) { second -> recorder.addFrame(frameAt(second * 1_000.0)) }

        val snapshot = recorder.lastMinute(199_000.0)

        assertEquals(61, snapshot.frames.size)
        assertEquals(139_000.0, snapshot.frames.first().atMs)
    }

    @Test
    fun aRecordingKeepsEverythingFromItsStartHoweverLongItRuns() {
        val recorder = DiagnosticsRecorder()
        recorder.addFrame(frameAt(500.0))
        recorder.startRecording(1_000.0)
        repeat(120) { second -> recorder.addFrame(frameAt(1_000.0 + second * 1_000.0)) }

        assertTrue(recorder.isRecording)
        assertFalse(recorder.isAtTimeLimit(299_000.0))
        assertTrue(recorder.isAtTimeLimit(301_000.0))
        val snapshot = assertNotNull(recorder.stopRecording(121_000.0))

        assertEquals(120, snapshot.frames.size)
        assertEquals(1_000.0, snapshot.startMs)
        assertFalse(recorder.isRecording)
        assertNull(recorder.stopRecording(122_000.0))
    }

    @Test
    fun theBuffersNeverGrowPastTheirLimit() {
        val recorder = DiagnosticsRecorder(DiagnosticsLimits(maxFrames = 10, maxEvents = 5))
        recorder.startRecording(0.0)
        repeat(50) { index ->
            recorder.addFrame(frameAt(index.toDouble()))
            recorder.addEvent(DiagnosticsEvent(index.toDouble(), "tap", "none"))
        }

        val snapshot = assertNotNull(recorder.stopRecording(50.0))

        assertEquals(10, snapshot.frames.size)
        assertEquals(5, snapshot.events.size)
        assertEquals(85, recorder.droppedCount)
    }

    @Test
    fun partsSavedDuringARecordingJoinBackIntoTheSameRecording() {
        val recorder = DiagnosticsRecorder()
        recorder.addEvent(DiagnosticsEvent(5.0, "log", "before"))
        recorder.startRecording(10.0)
        recorder.addFrame(frameAt(20.0))
        recorder.addReading(compassReading(21.0))
        recorder.addEvent(DiagnosticsEvent(22.0, "button", "new-scene"))
        val first = assertNotNull(recorder.nextPart(30.0))
        recorder.addFrame(frameAt(30.0))
        recorder.addReading(MotionReading.Quaternion(30.0, 31.0, 90, UnitQuaternion.IDENTITY))
        val second = assertNotNull(recorder.nextPart(40.0))

        val restored =
            DiagnosticsSnapshot.joined(
                listOf(first, second).map { part ->
                    part.copy(
                        frames =
                            DiagnosticsPartCodec.framesFromNumbers(DiagnosticsPartCodec.framesToNumbers(part.frames)),
                        readings =
                            DiagnosticsPartCodec.readingsFromNumbers(
                                DiagnosticsPartCodec.readingsToNumbers(part.readings),
                            ),
                    )
                },
            )

        val whole = assertNotNull(recorder.stopRecording(40.0))
        assertNotNull(restored)
        assertEquals(whole.readings, restored.readings)
        assertEquals(whole.events, restored.events)
        assertEquals(whole.frames.map { it.atMs }, restored.frames.map { it.atMs })
        assertTrue(whole.frames.first().live.angularDistanceTo(restored.frames.first().live) < Degrees(0.01f))
        assertNull(DiagnosticsSnapshot.joined(emptyList()))
    }

    @Test
    fun aKnownCoordinateIsNowhereInTheFiles() {
        val recorder = DiagnosticsRecorder()
        recorder.startRecording(0.0)
        recorder.addEvent(DiagnosticsEvent(1.0, "log", "stored {\"latitude\": $LATITUDE, \"longitude\": $LONGITUDE}"))
        recorder.addEvent(DiagnosticsEvent(2.0, "log", "early pair $LATITUDE, $LONGITUDE"))
        recorder.addEvent(DiagnosticsEvent(3.0, "log", "early lone value $LATITUDE"))
        recorder.addLocation(place(LATITUDE, LONGITUDE), ageMs = 120.0, atMs = 4.0)
        recorder.addLocation(place(LATITUDE + 0.0001, LONGITUDE), ageMs = 80.0, atMs = 5.0)
        recorder.addEvent(DiagnosticsEvent(6.0, "log", "alone $LONGITUDE then altitude=$ALTITUDE and lat $LATITUDE"))
        recorder.addEvent(DiagnosticsEvent(7.0, "log", "distance_m=1234.5 direction=south-east shift_x_m=-3.20"))

        val note = recorder.scrub("I stood at $LATITUDE $LONGITUDE")
        val files = filesOf(assertNotNull(recorder.stopRecording(10.0)), note)
        val everything = files.joinToString("\n") { it.text }

        listOf("51.88", "3.994", "63.7", "1234.5", "south-east", "3.20").forEach { secret ->
            assertFalse(everything.contains(secret), "Found $secret in the files")
        }
        assertTrue(everything.contains("accuracy_m=4.0 age_ms=120 moved_m=0.0"), everything)
        assertTrue(everything.contains("accuracy_m=4.0 age_ms=80 moved_m=11.1"), everything)
        assertTrue(everything.contains("alone ${CoordinateScrubber.REMOVED}"), everything)
    }

    @Test
    fun ordinaryNumbersInTheLogAreLeftAlone() {
        val scrubber = CoordinateScrubber()
        scrubber.remember(place(LATITUDE, LONGITUDE))
        val line = "[survey] fix #2 accuracyMeters=4.0 heading_deg=51.9 fps=59.940 size=1920x1080 latest=12"

        assertEquals(line, scrubber.scrub(line))
    }

    @Test
    fun theFilesHaveTheSameNamesAsAndroidAndTheTraceReplays() {
        val recorder = DiagnosticsRecorder()
        recorder.startRecording(0.0)
        recorder.addFrame(frameAt(16.0))
        recorder.addFrame(frameAt(33.0))
        recorder.addReading(compassReading(34.0))

        val files = filesOf(assertNotNull(recorder.stopRecording(40.0)), "note").associate { it.name to it.text }

        assertEquals(
            listOf("capture_metadata.json", "telemetry.csv", "sensor_trace.json", "motion.csv", "events.jsonl"),
            files.keys.toList(),
        )
        val frames = SensorTraceCodec.parseJson(files.getValue("sensor_trace.json")).frames
        assertEquals(2, frames.size)
        assertIs<TrackingInput.Gyro3Dof>(frames.first().toTrackingInput())
        val metadata = files.getValue("capture_metadata.json")
        assertTrue(metadata.contains("\"platform\": \"web\""), metadata)
        assertTrue(metadata.contains("    \"userAgent\": \"Test browser\""), metadata)
        assertTrue(metadata.contains("\"cameraVideo\": \"camera.mp4\""), metadata)
        assertTrue(metadata.contains("\"placedObjectCount\": 3"), metadata)
        assertTrue(metadata.contains("\"gitSha\": \"abc1234\""), metadata)
    }

    @Test
    fun theCompassColumnsCarryTheHeadingBesideTheAngles() {
        val recorder = DiagnosticsRecorder()
        recorder.startRecording(0.0)
        recorder.addReading(compassReading(34.0))

        val files = filesOf(assertNotNull(recorder.stopRecording(40.0)), "")
        val lines = files.first { it.name == "motion.csv" }.text.trim().lines()

        assertEquals(DiagnosticsBundle.MOTION_CSV_HEADER, lines.first())
        assertEquals("33.0,34.0,deviceorientation,10.500,120.250,-2.000,,,,,200.000,12.000,0", lines[1])
        assertEquals(lines.first().split(",").size, lines[1].split(",").size)
    }

    @Test
    fun repeatedSensorReadingsGiveOneTraceFrame() {
        val snapshot =
            DiagnosticsSnapshot(
                startMs = 0.0,
                endMs = 50.0,
                frames = listOf(16.0, 24.0, 32.0).map { frameAt(it).copy(sensorMs = 15.0) },
                readings = emptyList(),
                events = emptyList(),
            )

        assertEquals(1, snapshot.samples.size)
        assertEquals(15_000_000L, snapshot.samples.single().timestampNanos)
    }

    @Test
    fun aRecordingSaysWhichFramesWereWalkedAndSurvivesBeingStored() {
        val walked =
            listOf(null, WalkTracking.FOUND, WalkTracking.LOST).flatMap { walk ->
                listOf(true, false).map { hasMotion -> frameAt(20.0).copy(hasMotion = hasMotion, walk = walk) }
            }

        val restored = DiagnosticsPartCodec.framesFromNumbers(DiagnosticsPartCodec.framesToNumbers(walked))

        assertEquals(walked.map { it.hasMotion to it.walk }, restored.map { it.hasMotion to it.walk })
        assertEquals(
            listOf("GYRO_3DOF", "NO_MOTION", "TRACKING", "TRACKING", "PAUSED", "PAUSED"),
            restored.map { it.toSample(0.0).trackingLabel },
        )
        assertEquals("pure_3dof", modeIn(walked.take(2)))
        assertEquals("web_walk_around", modeIn(walked.drop(2)))
        assertEquals("pure_3dof_and_web_walk_around", modeIn(walked))
    }

    private fun modeIn(frames: List<DiagnosticsFrame>): String {
        val snapshot = DiagnosticsSnapshot(0.0, 50.0, frames, readings = emptyList(), events = emptyList())
        val metadata = filesOf(snapshot, "").first().text
        return assertNotNull(Regex("\"mode\": \"([^\"]*)\"").find(metadata)).groupValues[1]
    }

    private fun filesOf(
        snapshot: DiagnosticsSnapshot,
        note: String,
    ): List<CaptureTextFile> {
        val facts =
            CaptureFacts().apply {
                put(CaptureFacts.APP, CaptureFacts.COMMIT, "abc1234")
                put("browser", "userAgent", "Test browser")
                put(DiagnosticsBundle.SCENE_FACTS, DiagnosticsBundle.SCENE_OBJECTS_FACT, "3")
            }
        val stored = CaptureFacts.fromFlatList(facts.toFlatList())
        val build = stored.buildInfo()
        val metadata = DiagnosticsBundle.metadataFile(snapshot, build, stored.browserInfo("camera.mp4"), note)
        return listOf(metadata) + DiagnosticsBundle.dataFiles(snapshot, build)
    }

    private fun frameAt(atMs: Double): DiagnosticsFrame =
        DiagnosticsFrame(
            atMs = atMs,
            sensorMs = atMs,
            hasMotion = true,
            live = turned,
            drawn = DisplayAlignedRotation(UnitQuaternion.IDENTITY),
            displayRotation = DisplayRotation.ROTATION_0,
            yawNudge = Degrees.ZERO,
            frameDeltaMs = 16.5f,
        )

    private fun compassReading(arrivalMs: Double): MotionReading =
        MotionReading.Euler(
            eventMs = arrivalMs - 1.0,
            arrivalMs = arrivalMs,
            screenAngle = 0,
            alpha = PreciseDegrees(10.5),
            beta = PreciseDegrees(120.25),
            gamma = PreciseDegrees(-2.0),
            compassHeading = PreciseDegrees(200.0),
            compassAccuracy = PreciseDegrees(12.0),
        )

    private fun place(
        latitude: Double,
        longitude: Double,
    ): GeoOrigin =
        GeoOrigin(
            latitude = Latitude.clamped(latitude),
            longitude = Longitude.clamped(longitude),
            altitudeMeters = Meters(ALTITUDE),
            accuracyMeters = PositiveMeters.require(4f),
        )

    private companion object {
        const val LATITUDE = 51.8812345
        const val LONGITUDE = -3.9943217
        const val ALTITUDE = 63.75f
    }
}
