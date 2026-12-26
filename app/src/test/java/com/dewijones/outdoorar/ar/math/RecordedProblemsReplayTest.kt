package com.dewijones.outdoorar.ar.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RecordedProblemsReplayTest {
    @Test
    fun everyRecordedProblemReplaysWithoutLagOrBrokenPoses() {
        val recordings = recordedProblems()
        assertTrue("There is no trace in $FOLDER", recordings.isNotEmpty())
        recordings.forEach(::assertReplaysCleanly)
    }

    private fun assertReplaysCleanly(file: File) {
        val document = file.inputStream().use { SensorTraceCodec.parseStream(it, gzipped = true) }
        assertTrue("${file.name} holds no motion", document.frames.size > 1)
        assertEquals("${file.name} must start at zero, so it says nothing about when", 0L, firstTimestamp(document))

        val filter = AntiJumpPoseFilter()
        var previousTimestampNs = -1L
        for (sample in document.frames) {
            val place = "${file.name} frame ${sample.frame}"
            assertTrue("$place comes after the one before", sample.timestampNs > previousTimestampNs)
            previousTimestampNs = sample.timestampNs

            val input = sample.toTrackingInput()
            val drawn = filter.step(input).orientation
            assertEquals("$place is a real direction", 1f, drawn.quaternion.length(), UNIT_LENGTH_TOLERANCE)
            if (input is TrackingInput.Gyro3Dof) {
                val wanted = RotationMath.applyYawNudge(input.imuOrientation, input.yawNudge)
                val lag = wanted.angularDistanceTo(drawn)
                assertTrue("$place is drawn ${lag.value} degrees away from where the phone points", lag < NO_LAG)
            }
        }
    }

    private fun firstTimestamp(document: SensorTraceDocument): Long = document.frames.first().timestampNs

    private fun recordedProblems(): List<File> {
        val folder = requireNotNull(javaClass.classLoader?.getResource(FOLDER)) { "Missing folder $FOLDER" }
        return File(folder.toURI()).listFiles { file -> file.name.endsWith(".json.gz") }.orEmpty().sortedBy { it.name }
    }

    private companion object {
        const val FOLDER = "traces/recordings"
        const val UNIT_LENGTH_TOLERANCE = 1e-3f
        val NO_LAG = Degrees(0.1f)
    }
}
