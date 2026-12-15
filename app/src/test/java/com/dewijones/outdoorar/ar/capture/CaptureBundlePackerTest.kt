package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.AntiJumpPoseFilter
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.Seconds
import com.dewijones.outdoorar.ar.math.SensorTraceCodec
import com.dewijones.outdoorar.ar.math.TrackingSource
import com.dewijones.outdoorar.ar.math.Vec3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class CaptureBundlePackerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun packsTelemetryOnlyBundleWithReplayableSensorTraceAndZeroSecrets() {
        val outputDir = tempFolder.newFolder("captures")
        val samples = buildSampleSequence()
        val metadata = buildTestMetadata(TelemetryRecorder.computeSummary(samples), note = "Bright garden sky test")

        val result =
            CaptureBundlePacker.packBundle(
                outputDir = outputDir,
                metadata = metadata,
                samples = samples,
                arCoreMp4File = null,
                timestampUtc = "20261215_150000",
            ).getOrThrow()

        assertEquals("capture_20261215_150000_f3451ad.zip", result.fileName)
        assertFalse(result.includesArCoreMp4)
        assertTrue(result.fileSizeBytes > 0L)

        ZipFile(result.zipFile).use { zip ->
            val metadataEntry = zip.getEntry(CaptureBundlePacker.METADATA_ENTRY)
            val csvEntry = zip.getEntry(CaptureBundlePacker.TELEMETRY_CSV_ENTRY)
            val traceEntry = zip.getEntry(CaptureBundlePacker.SENSOR_TRACE_ENTRY)
            assertNotNull(metadataEntry)
            assertNotNull(csvEntry)
            assertNotNull(traceEntry)
            assertEquals(null, zip.getEntry(CaptureBundlePacker.ARCORE_MP4_ENTRY))

            val metadataText = zip.getInputStream(metadataEntry).bufferedReader().use { it.readText() }
            assertTrue(metadataText.contains("\"gitSha\": \"f3451ad\""))
            assertTrue(metadataText.contains("\"userNote\": \"Bright garden sky test\""))
            assertTrue(metadataText.contains("\"includesArCoreMp4\": false"))
            assertFalse(metadataText.contains("githubPat", ignoreCase = true))
            assertFalse(metadataText.contains("token", ignoreCase = true))
            assertFalse(metadataText.contains("ghp_"))

            val traceText = zip.getInputStream(traceEntry).bufferedReader().use { it.readText() }
            val parsedDoc = SensorTraceCodec.parseJson(traceText)
            assertEquals(samples.size, parsedDoc.frames.size)

            val filter = AntiJumpPoseFilter()
            val outputs = parsedDoc.frames.map { frame -> filter.step(frame.toTrackingInput()) }
            assertEquals(TrackingSource.ARCORE_TRACKING, outputs.first().source)
            assertEquals(TrackingSource.ARCORE_IMU_FALLBACK, outputs.last().source)
        }
    }

    @Test
    fun streamsArCoreMp4ByteIdenticallyWhenPresent() {
        val outputDir = tempFolder.newFolder("captures_mp4")
        val fakeMp4 = File(tempFolder.root, "garden_arcore.mp4")
        val mp4Payload = ByteArray(150_000) { idx -> (idx * 31 and 0xFF).toByte() }
        fakeMp4.writeBytes(mp4Payload)

        val samples = buildSampleSequence()
        val metadata = buildTestMetadata(TelemetryRecorder.computeSummary(samples))

        val result =
            CaptureBundlePacker.packBundle(
                outputDir = outputDir,
                metadata = metadata,
                samples = samples,
                arCoreMp4File = fakeMp4,
                timestampUtc = "20261215_150500",
            ).getOrThrow()

        assertTrue(result.includesArCoreMp4)
        ZipFile(result.zipFile).use { zip ->
            val mp4Entry = zip.getEntry(CaptureBundlePacker.ARCORE_MP4_ENTRY)
            assertNotNull(mp4Entry)
            val extracted = zip.getInputStream(mp4Entry).use { it.readBytes() }
            assertArrayEquals(mp4Payload, extracted)

            val metaEntry = zip.getEntry(CaptureBundlePacker.METADATA_ENTRY)
            val metaText = zip.getInputStream(metaEntry).bufferedReader().use { it.readText() }
            assertTrue(metaText.contains("\"includesArCoreMp4\": true"))
        }
    }

    private fun buildSampleSequence(): List<CaptureFrameSample> {
        val ori1 = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(10f), Degrees(5f))
        val ori2 = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(14f), Degrees(7f))
        val ori3 = SensorTraceCodec.yawPitchToAlignedRotation(Degrees(18f), Degrees(35f))
        return listOf(
            CaptureFrameSample(
                elapsedSeconds = Seconds.require(0.033f),
                timestampNanos = 33_000_000L,
                sessionModeName = "arcore_live",
                trackingLabel = "TRACKING",
                yaw = Degrees(10f),
                pitch = Degrees(5f),
                rawImuOrientation = ori1,
                arCoreOrientation = ori1,
                arCorePosition = Vec3(0.1f, 0f, -0.2f),
            ),
            CaptureFrameSample(
                elapsedSeconds = Seconds.require(0.066f),
                timestampNanos = 66_000_000L,
                sessionModeName = "arcore_live",
                trackingLabel = "TRACKING",
                yaw = Degrees(14f),
                pitch = Degrees(7f),
                rawImuOrientation = ori2,
                arCoreOrientation = ori2,
                arCorePosition = Vec3(0.2f, 0f, -0.4f),
            ),
            CaptureFrameSample(
                elapsedSeconds = Seconds.require(0.100f),
                timestampNanos = 100_000_000L,
                sessionModeName = "arcore_live",
                trackingLabel = "PAUSED",
                yaw = Degrees(18f),
                pitch = Degrees(35f),
                rawImuOrientation = ori3,
                arCoreOrientation = ori2,
                arCorePosition = Vec3(0.2f, 0f, -0.4f),
            ),
        )
    }

    private fun buildTestMetadata(
        summary: TelemetrySummary,
        note: String = "",
    ): CaptureMetadata =
        CaptureMetadata(
            buildInfo =
                CaptureBuildInfo(
                    appVersionName = "0.1.0",
                    appVersionCode = 1,
                    gitSha = "f3451ad",
                    buildTimeUtc = "2026-12-15T15:00:00Z",
                ),
            deviceInfo =
                CaptureDeviceInfo(
                    deviceManufacturer = "Google",
                    deviceModel = "Pixel 7",
                    androidSdkInt = 35,
                    androidRelease = "15",
                    arCoreVersion = "1.46.0",
                ),
            mode = "arcore_hybrid",
            opacity = Opacity.DEFAULT,
            yawNudge = Degrees(3.5f),
            landmarkCount = 6,
            telemetrySummary = summary,
            userNote = note,
        )
}
