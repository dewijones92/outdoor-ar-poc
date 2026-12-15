package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GitHubCaptureUploaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun validatesRepoSlugFormats() {
        assertTrue(GitHubCaptureUploader.isValidRepoSlug("dewijones92/outdoor-ar-captures"))
        assertTrue(GitHubCaptureUploader.isValidRepoSlug("org_name/repo.name-1"))
        assertFalse(GitHubCaptureUploader.isValidRepoSlug(""))
        assertFalse(GitHubCaptureUploader.isValidRepoSlug("only-owner"))
        assertFalse(GitHubCaptureUploader.isValidRepoSlug("owner/repo/extra"))
        assertFalse(GitHubCaptureUploader.isValidRepoSlug("https://github.com/owner/repo"))
    }

    @Test
    fun stripsUploadUrlTemplateAndBuildsAssetEndpoint() {
        val raw = "https://uploads.github.com/repos/dewijones92/outdoor-ar-captures/releases/42/assets{?name,label}"
        assertEquals(
            "https://uploads.github.com/repos/dewijones92/outdoor-ar-captures/releases/42/assets",
            GitHubCaptureUploader.stripUploadUrlTemplate(raw),
        )
        assertEquals(
            "https://uploads.github.com/repos/dewijones92/outdoor-ar-captures/releases/42/assets?name=capture_1.zip",
            GitHubCaptureUploader.buildAssetUploadUrl(raw, "capture_1.zip"),
        )
    }

    @Test
    fun buildsReleaseTagAndJsonWithoutSecrets() {
        val tag = GitHubCaptureUploader.buildReleaseTag("f3451ad", timestampUtc = "20261215-150000")
        assertEquals("capture-20261215-150000-f3451ad", tag)

        val json = GitHubCaptureUploader.buildReleaseRequestJson(tag, sampleMetadata())
        assertTrue(json.contains("\"tag_name\":\"capture-20261215-150000-f3451ad\""))
        assertTrue(json.contains("Pixel 7"))
        assertTrue(json.contains("Garden loop"))
        assertFalse(json.contains("ghp_"))
        assertFalse(json.contains("github_pat_"))
    }

    @Test
    fun uploadBundleFailsFastOnMissingTokenOrInvalidRepo() =
        runBlocking {
            val zipFile = tempFolder.newFile("capture_test.zip").apply { writeText("zip") }
            val metadata = sampleMetadata()

            val missingToken =
                GitHubCaptureUploader.uploadBundle(
                    repoSlug = "dewijones92/outdoor-ar-captures",
                    pat = "   ",
                    zipFile = zipFile,
                    metadata = metadata,
                )
            assertEquals(UploadOutcome.MissingToken, missingToken)

            val badRepo =
                GitHubCaptureUploader.uploadBundle(
                    repoSlug = "invalid-slug",
                    pat = "dummy-token-value",
                    zipFile = zipFile,
                    metadata = metadata,
                )
            assertTrue(badRepo is UploadOutcome.InvalidRepo)
        }

    private fun sampleMetadata(): CaptureMetadata =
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
            yawNudge = Degrees.ZERO,
            landmarkCount = 6,
            telemetrySummary = TelemetrySummary(frameCount = 120, durationSeconds = 4f, averageFps = 30f),
            userNote = "Garden loop",
            includesArCoreMp4 = true,
        )
}
