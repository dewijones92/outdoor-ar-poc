package com.dewijones.outdoorar.ar.capture

import java.io.File

data class CaptureBundleResult(
    val zipFile: File,
    val fileName: String,
    val fileSizeBytes: Long,
    val includesArCoreMp4: Boolean,
    val summary: TelemetrySummary,
)

sealed interface SendTarget {
    data object ShareSheet : SendTarget

    data class PrivateGitHubRelease(val repoSlug: String) : SendTarget
}
