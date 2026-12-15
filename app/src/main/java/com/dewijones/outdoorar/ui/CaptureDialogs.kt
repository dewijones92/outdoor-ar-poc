package com.dewijones.outdoorar.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dewijones.outdoorar.BuildConfig
import com.dewijones.outdoorar.ar.arcore.ArCoreHybridController
import com.dewijones.outdoorar.ar.capture.CaptureBuildInfo
import com.dewijones.outdoorar.ar.capture.CaptureBundlePacker
import com.dewijones.outdoorar.ar.capture.CaptureBundleResult
import com.dewijones.outdoorar.ar.capture.CaptureDeviceInfo
import com.dewijones.outdoorar.ar.capture.CaptureFrameSample
import com.dewijones.outdoorar.ar.capture.CaptureMetadata
import com.dewijones.outdoorar.ar.capture.CaptureSharer
import com.dewijones.outdoorar.ar.capture.CaptureUploadConfig
import com.dewijones.outdoorar.ar.capture.GitHubCaptureUploader
import com.dewijones.outdoorar.ar.capture.TelemetryRecorder
import com.dewijones.outdoorar.ar.capture.TelemetrySummary
import com.dewijones.outdoorar.ar.capture.UploadOutcome
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.ArSessionMode
import com.dewijones.outdoorar.ar.state.CapturePhase
import com.dewijones.outdoorar.ar.state.SendState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class PendingCaptureArchive(
    val samples: List<CaptureFrameSample>,
    val arCoreMp4File: File?,
    val baseMetadata: CaptureMetadata,
    val lastPackedNote: String,
    val zipFile: File,
)

@Composable
fun SendCaptureDialog(
    readyPhase: CapturePhase.Ready,
    uploadConfig: CaptureUploadConfig,
    note: String,
    onNoteChanged: (String) -> Unit,
    onShareClick: () -> Unit,
    onUploadGitHubClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isUploading = readyPhase.sendState is SendState.Uploading
    val summary = readyPhase.summary

    AlertDialog(
        onDismissRequest = {
            if (!isUploading) onDismiss()
        },
        title = {
            Text(text = "Field Capture Ready")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = readyPhase.fileName,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                )
                Text(
                    text =
                        String.format(
                            Locale.US,
                            "Size: %s | Frames: %d (%.1fs, %.1f fps)",
                            formatFileSize(readyPhase.fileSizeBytes),
                            summary.frameCount,
                            summary.durationSeconds,
                            summary.averageFps,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text =
                        String.format(
                            Locale.US,
                            "ARCore MP4: %s | Blends: %d | Paused: %d",
                            if (readyPhase.includesMp4) "Included" else "Telemetry only",
                            summary.slerpBlendCount,
                            summary.pausedFrameCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Build: v${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChanged,
                    label = { Text("Quick note (optional)") },
                    placeholder = { Text("e.g. Back garden bright sun, 12m tree test") },
                    singleLine = false,
                    maxLines = 2,
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth(),
                )

                SendStateBanner(sendState = readyPhase.sendState)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onShareClick,
                        enabled = !isUploading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "Share / Drive", maxLines = 1)
                    }
                    Button(
                        onClick = onUploadGitHubClick,
                        enabled = !isUploading && uploadConfig.hasToken,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (isUploading) "Uploading..." else "Upload GitHub",
                            maxLines = 1,
                        )
                    }
                }

                if (!uploadConfig.hasToken) {
                    Text(
                        text =
                            "Direct upload to ${uploadConfig.githubRepo} requires a fine-grained PAT in Settings " +
                                "(or use Share / Drive with zero setup).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUploading,
            ) {
                Text(text = "Done")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onOpenSettingsClick,
                enabled = !isUploading,
            ) {
                Text(text = "Settings")
            }
        },
    )
}

@Composable
private fun SendStateBanner(sendState: SendState) {
    when (sendState) {
        is SendState.Idle -> Unit
        is SendState.Uploading ->
            Text(
                text = "Uploading capture archive to private GitHub release...",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        is SendState.Sent ->
            Text(
                text = "Sent via ${sendState.destinationLabel}: ${sendState.detail}",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF4CAF50),
            )
        is SendState.Failed ->
            Text(
                text = "Send failed: ${sendState.reason}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
    }
}

@Composable
fun CaptureSettingsDialog(
    initialConfig: CaptureUploadConfig,
    onSave: (repoSlug: String, pat: String?) -> Unit,
    onClearPat: () -> Unit,
    onDismiss: () -> Unit,
) {
    var repoSlug by remember(initialConfig) { mutableStateOf(initialConfig.githubRepo) }
    var patInput by remember(initialConfig) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "Capture Upload Settings")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text =
                        "Optional 1-tap upload to a private GitHub repository using a fine-grained PAT " +
                            "scoped strictly to Contents: Read and write.",
                    style = MaterialTheme.typography.bodySmall,
                )

                OutlinedTextField(
                    value = repoSlug,
                    onValueChange = { repoSlug = it },
                    label = { Text("Private GitHub Repo (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = patInput,
                    onValueChange = { patInput = it },
                    label = {
                        Text(
                            if (initialConfig.hasToken) {
                                "Replace PAT (leave blank to keep stored)"
                            } else {
                                "Fine-grained GitHub PAT"
                            },
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text =
                        if (initialConfig.hasToken) {
                            "Status: PAT encrypted in Android Keystore."
                        } else {
                            "Status: No PAT stored (Share / Drive works without a token)."
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (initialConfig.hasToken) {
                    OutlinedButton(
                        onClick = {
                            onClearPat()
                            patInput = ""
                        },
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                    ) {
                        Text(text = "Clear Stored PAT")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectivePat =
                        if (patInput.isNotBlank()) {
                            patInput.trim()
                        } else {
                            initialConfig.githubPat
                        }
                    onSave(repoSlug.trim(), effectivePat)
                },
            ) {
                Text(text = "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        },
    )
}

fun buildCaptureMetadata(
    context: Context,
    mode: String,
    opacity: Opacity,
    yawNudge: Degrees,
    landmarkCount: Int,
    includesArCoreMp4: Boolean,
    summary: TelemetrySummary,
    userNote: String = "",
    activeSceneId: String? = null,
    activeSceneName: String? = null,
    placedObjectCount: Int = 0,
): CaptureMetadata =
    CaptureMetadata(
        buildInfo =
            CaptureBuildInfo(
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                gitSha = BuildConfig.GIT_SHA,
                buildTimeUtc = BuildConfig.BUILD_TIME_UTC,
            ),
        deviceInfo =
            CaptureDeviceInfo(
                deviceManufacturer = Build.MANUFACTURER ?: "unknown",
                deviceModel = Build.MODEL ?: "unknown",
                androidSdkInt = Build.VERSION.SDK_INT,
                androidRelease = Build.VERSION.RELEASE ?: "unknown",
                arCoreVersion = resolveArCorePackageVersion(context),
            ),
        mode = mode,
        opacity = opacity,
        yawNudge = yawNudge,
        landmarkCount = landmarkCount,
        telemetrySummary = summary,
        userNote = userNote,
        includesArCoreMp4 = includesArCoreMp4,
        activeSceneId = activeSceneId,
        activeSceneName = activeSceneName,
        placedObjectCount = placedObjectCount,
    )

@Suppress("DEPRECATION")
private fun resolveArCorePackageVersion(context: Context): String =
    runCatching {
        context.packageManager.getPackageInfo("com.google.ar.core", 0).versionName ?: "installed"
    }.getOrElse { "not-installed" }

data class CaptureStopContext(
    val context: Context,
    val state: ArEngineState,
    val yawNudge: Degrees,
    val landmarkCount: Int,
    val arCoreController: ArCoreHybridController,
    val telemetryRecorder: TelemetryRecorder,
    val coroutineScope: CoroutineScope,
)

object CaptureFlowActions {
    fun toggleCapture(
        stopCtx: CaptureStopContext,
        onArchiveReady: (PendingCaptureArchive) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        if (stopCtx.state.isFieldCapturing) {
            stopAndPackCapture(stopCtx, onArchiveReady, dispatch)
        } else {
            startCapture(stopCtx.state, stopCtx.arCoreController, stopCtx.telemetryRecorder, dispatch)
        }
    }

    fun startCapture(
        state: ArEngineState,
        arCoreController: ArCoreHybridController,
        telemetryRecorder: TelemetryRecorder,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        telemetryRecorder.start()
        var includesMp4 = false
        if (state.canRecord) {
            arCoreController.startRecording()
                .onSuccess { name ->
                    includesMp4 = true
                    dispatch(ArEngineAction.RecordingStarted(name))
                }
                .onFailure { exc ->
                    dispatch(
                        ArEngineAction.RecordingFailed(
                            exc.message ?: "MP4 recording unavailable; capturing telemetry only",
                        ),
                    )
                }
        }
        dispatch(
            ArEngineAction.CaptureStarted(
                startedAtEpochMs = System.currentTimeMillis(),
                includesArCoreMp4 = includesMp4,
            ),
        )
    }

    fun stopAndPackCapture(
        stopCtx: CaptureStopContext,
        onArchiveReady: (PendingCaptureArchive) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        dispatch(ArEngineAction.CaptureStopRequested)
        val mp4File =
            if (stopCtx.state.isRecording) {
                val stopped = stopCtx.arCoreController.stopRecording().getOrNull()
                dispatch(ArEngineAction.RecordingStopped(stopped?.name))
                stopped
            } else {
                null
            }
        val snapshot = stopCtx.telemetryRecorder.stopAndSnapshot()
        val modeLabel =
            when (stopCtx.state.sessionMode) {
                is ArSessionMode.Pure3DoF -> "3dof_sphere"
                is ArSessionMode.ArCoreLive -> "arcore_hybrid"
                is ArSessionMode.ArCoreReplay -> "arcore_replay"
            }
        val activeScene = stopCtx.state.sceneEditor.activeScene
        val metadata =
            buildCaptureMetadata(
                context = stopCtx.context,
                mode = modeLabel,
                opacity = stopCtx.state.opacity,
                yawNudge = stopCtx.yawNudge,
                landmarkCount = stopCtx.landmarkCount,
                includesArCoreMp4 = mp4File != null,
                summary = snapshot.summary,
                activeSceneId = activeScene?.id?.value,
                activeSceneName = activeScene?.name,
                placedObjectCount = activeScene?.objects?.size ?: 0,
            )
        stopCtx.coroutineScope.launch {
            val packed =
                withContext(Dispatchers.IO) {
                    CaptureBundlePacker.packBundle(
                        outputDir = CaptureBundlePacker.defaultCapturesDir(stopCtx.context),
                        metadata = metadata,
                        samples = snapshot.samples,
                        arCoreMp4File = mp4File,
                    )
                }
            packed
                .onSuccess { result ->
                    onArchiveReady(
                        PendingCaptureArchive(
                            samples = snapshot.samples,
                            arCoreMp4File = mp4File,
                            baseMetadata = metadata.copy(includesArCoreMp4 = result.includesArCoreMp4),
                            lastPackedNote = "",
                            zipFile = result.zipFile,
                        ),
                    )
                    dispatch(
                        ArEngineAction.CapturePacked(
                            bundlePath = result.zipFile.absolutePath,
                            fileName = result.fileName,
                            fileSizeBytes = result.fileSizeBytes,
                            includesMp4 = result.includesArCoreMp4,
                            summary = result.summary,
                        ),
                    )
                }
                .onFailure { exc ->
                    dispatch(ArEngineAction.CaptureFailed(exc.message ?: "Failed to pack capture bundle"))
                }
        }
    }

    fun shareArchive(
        context: Context,
        archive: PendingCaptureArchive,
        note: String,
        coroutineScope: CoroutineScope,
        onArchiveUpdated: (PendingCaptureArchive) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        coroutineScope.launch {
            ensureArchiveMatchesNote(context, archive, note)
                .onSuccess { (updated, _) ->
                    onArchiveUpdated(updated)
                    CaptureSharer.shareBundle(context, updated.zipFile)
                        .onSuccess {
                            dispatch(ArEngineAction.SendSucceeded("Share Sheet", updated.zipFile.name))
                        }
                        .onFailure { exc ->
                            dispatch(ArEngineAction.SendFailed(exc.message ?: "Unable to open share sheet"))
                        }
                }
                .onFailure { exc ->
                    dispatch(ArEngineAction.SendFailed(exc.message ?: "Unable to pack note into bundle"))
                }
        }
    }

    fun uploadArchiveToGitHub(
        context: Context,
        archive: PendingCaptureArchive,
        note: String,
        uploadConfig: CaptureUploadConfig,
        coroutineScope: CoroutineScope,
        onArchiveUpdated: (PendingCaptureArchive) -> Unit,
        dispatch: (ArEngineAction) -> Unit,
    ) {
        dispatch(ArEngineAction.SendStarted)
        coroutineScope.launch {
            ensureArchiveMatchesNote(context, archive, note)
                .onSuccess { (updated, _) ->
                    onArchiveUpdated(updated)
                    val outcome =
                        GitHubCaptureUploader.uploadBundle(
                            repoSlug = uploadConfig.githubRepo,
                            pat = uploadConfig.githubPat,
                            zipFile = updated.zipFile,
                            metadata = updated.baseMetadata,
                        )
                    dispatch(outcomeToAction(outcome))
                }
                .onFailure { exc ->
                    dispatch(ArEngineAction.SendFailed(exc.message ?: "Unable to prepare bundle for upload"))
                }
        }
    }

    private fun outcomeToAction(outcome: UploadOutcome): ArEngineAction =
        when (outcome) {
            is UploadOutcome.Success -> ArEngineAction.SendSucceeded("GitHub", outcome.releaseUrl)
            is UploadOutcome.MissingToken -> ArEngineAction.SendFailed("Configure a fine-grained PAT in Settings")
            is UploadOutcome.InvalidRepo -> ArEngineAction.SendFailed("Invalid repo slug: ${outcome.repoSlug}")
            is UploadOutcome.HttpFailure -> ArEngineAction.SendFailed(outcome.message)
            is UploadOutcome.NetworkFailure -> ArEngineAction.SendFailed(outcome.message)
        }
}

@Composable
fun CaptureModalHost(
    readyCapture: CapturePhase.Ready?,
    showSettingsDialog: Boolean,
    uploadConfig: CaptureUploadConfig,
    captureNote: String,
    onNoteChanged: (String) -> Unit,
    onShareClick: () -> Unit,
    onUploadGitHubClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onDismissCapture: () -> Unit,
    onSaveSettings: (String, String?) -> Unit,
    onClearPat: () -> Unit,
    onDismissSettings: () -> Unit,
) {
    if (readyCapture != null) {
        SendCaptureDialog(
            readyPhase = readyCapture,
            uploadConfig = uploadConfig,
            note = captureNote,
            onNoteChanged = onNoteChanged,
            onShareClick = onShareClick,
            onUploadGitHubClick = onUploadGitHubClick,
            onOpenSettingsClick = onOpenSettingsClick,
            onDismiss = onDismissCapture,
        )
    }
    if (showSettingsDialog) {
        CaptureSettingsDialog(
            initialConfig = uploadConfig,
            onSave = onSaveSettings,
            onClearPat = onClearPat,
            onDismiss = onDismissSettings,
        )
    }
}

private fun formatFileSize(bytes: Long): String =
    when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

suspend fun ensureArchiveMatchesNote(
    context: Context,
    archive: PendingCaptureArchive,
    note: String,
): Result<Pair<PendingCaptureArchive, CaptureBundleResult?>> =
    withContext(Dispatchers.IO) {
        val cleaned = note.trim()
        if (cleaned == archive.lastPackedNote && archive.zipFile.isFile) {
            return@withContext Result.success(archive to null)
        }
        val updatedMetadata = archive.baseMetadata.copy(userNote = cleaned)
        CaptureBundlePacker.packBundle(
            outputDir = CaptureBundlePacker.defaultCapturesDir(context),
            metadata = updatedMetadata,
            samples = archive.samples,
            arCoreMp4File = archive.arCoreMp4File,
        ).map { repacked ->
            if (archive.zipFile.isFile && archive.zipFile.absolutePath != repacked.zipFile.absolutePath) {
                archive.zipFile.delete()
            }
            val updatedArchive =
                archive.copy(
                    baseMetadata = updatedMetadata,
                    lastPackedNote = cleaned,
                    zipFile = repacked.zipFile,
                )
            updatedArchive to repacked
        }
    }
