package com.dewijones.outdoorar.ar.state

import com.dewijones.outdoorar.ar.capture.TelemetrySummary
import com.dewijones.outdoorar.ar.math.Opacity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArEngineReducerTest {
    @Test
    fun initialStateIsPure3DoFWithNoCameraUntilResumed() {
        val initial = ArEngineState()
        assertEquals(ArSessionMode.Pure3DoF, initial.sessionMode)
        assertEquals(CameraOwner.NONE, initial.cameraOwner)
        assertFalse(initial.canRecord)

        val resumed = ArEngineReducer.reduce(initial, ArEngineAction.LifecycleResumed)
        assertEquals(CameraOwner.CAMERAX, resumed.cameraOwner)
        assertFalse(resumed.canRecord)
    }

    @Test
    fun selectingArCoreLiveReleasesCameraXDuringAcquisitionAndHandsOverOnResume() {
        var state = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)
        assertEquals(CameraOwner.CAMERAX, state.cameraOwner)

        state = ArEngineReducer.reduce(state, ArEngineAction.SelectArCoreLive)
        assertEquals(
            ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Acquiring, RecordingPhase.Idle),
            state.sessionMode,
        )
        // CameraX must unbind during Acquiring so ARCore can open the rear camera cleanly.
        assertEquals(CameraOwner.NONE, state.cameraOwner)
        assertFalse(state.canRecord)

        state = ArEngineReducer.reduce(state, ArEngineAction.ArCoreSessionResumed)
        assertEquals(
            ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Active, RecordingPhase.Idle),
            state.sessionMode,
        )
        assertEquals(CameraOwner.ARCORE, state.cameraOwner)
        assertTrue(state.canRecord)
    }

    @Test
    fun recordingIsBlockedInPure3DoFAndReplayAndFallbackStates() {
        val pure = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)
        val pureAfterRec = ArEngineReducer.reduce(pure, ArEngineAction.RecordingStarted("bad.mp4"))
        assertEquals(pure, pureAfterRec)
        assertFalse(pureAfterRec.isRecording)

        val acquiring = ArEngineReducer.reduce(pure, ArEngineAction.SelectArCoreLive)
        assertEquals(acquiring, ArEngineReducer.reduce(acquiring, ArEngineAction.RecordingStarted("bad.mp4")))

        val fallback = ArEngineReducer.reduce(acquiring, ArEngineAction.ArCoreSessionFailed("No ARCore"))
        assertEquals(CameraOwner.CAMERAX, fallback.cameraOwner)
        assertEquals(fallback, ArEngineReducer.reduce(fallback, ArEngineAction.RecordingStarted("bad.mp4")))

        var replay = ArEngineReducer.reduce(pure, ArEngineAction.StartReplayRequested("content://test/1.mp4"))
        replay = ArEngineReducer.reduce(replay, ArEngineAction.ReplayStarted("1.mp4"))
        assertEquals(replay, ArEngineReducer.reduce(replay, ArEngineAction.RecordingStarted("bad.mp4")))
        assertFalse(replay.isRecording)
    }

    @Test
    fun recordingLifecycleTransitionsCleanlyAndAutoStopsOnPause() {
        var state = ArEngineState()
        state = ArEngineReducer.reduce(state, ArEngineAction.LifecycleResumed)
        state = ArEngineReducer.reduce(state, ArEngineAction.SelectArCoreLive)
        state = ArEngineReducer.reduce(state, ArEngineAction.ArCoreSessionResumed)
        state = ArEngineReducer.reduce(state, ArEngineAction.RecordingStarted("arcore_123.mp4"))

        assertTrue(state.isRecording)
        assertEquals("Recording arcore_123.mp4", state.bannerMessage)

        val paused = ArEngineReducer.reduce(state, ArEngineAction.LifecyclePaused)
        assertFalse(paused.isRecording)
        assertEquals(CameraOwner.NONE, paused.cameraOwner)
        assertEquals(
            ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Acquiring, RecordingPhase.Idle),
            paused.sessionMode,
        )

        val stopped = ArEngineReducer.reduce(state, ArEngineAction.RecordingStopped("arcore_123.mp4"))
        assertFalse(stopped.isRecording)
        assertEquals("Saved dataset arcore_123.mp4", stopped.bannerMessage)
    }

    @Test
    fun replayLifecycleTransitionsBetweenStartingPlayingFinishedFailedAndExit() {
        var state = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)
        state = ArEngineReducer.reduce(state, ArEngineAction.StartReplayRequested("content://docs/walk.mp4"))
        assertTrue(state.isReplaying)
        assertEquals(CameraOwner.NONE, state.cameraOwner)

        state = ArEngineReducer.reduce(state, ArEngineAction.ReplayStarted("walk.mp4"))
        assertEquals(CameraOwner.ARCORE, state.cameraOwner)
        assertEquals(
            ArSessionMode.ArCoreReplay("content://docs/walk.mp4", PlaybackPhase.Playing("walk.mp4")),
            state.sessionMode,
        )

        state = ArEngineReducer.reduce(state, ArEngineAction.ReplayFinished("walk.mp4"))
        assertEquals(
            ArSessionMode.ArCoreReplay("content://docs/walk.mp4", PlaybackPhase.Finished("walk.mp4")),
            state.sessionMode,
        )

        val exited = ArEngineReducer.reduce(state, ArEngineAction.ExitReplayRequested)
        assertFalse(exited.isReplaying)
        assertEquals(
            ArSessionMode.ArCoreLive(ArCoreHardwarePhase.Acquiring, RecordingPhase.Idle),
            exited.sessionMode,
        )
        assertNull(exited.bannerMessage)

        val failed = ArEngineReducer.reduce(state, ArEngineAction.ReplayFailed("Incompatible MP4"))
        assertFalse(failed.isReplaying)
        assertEquals(CameraOwner.CAMERAX, failed.cameraOwner)
        assertEquals("Incompatible MP4", failed.bannerMessage)
    }

    @Test
    fun opacityAndTextureActionsUpdateStateWithoutMutatingSessionMode() {
        var state = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.SetOpacity(Opacity.clamped(0.4f)))
        assertEquals(40, state.opacity.percentInt())

        state = ArEngineReducer.reduce(state, ArEngineAction.TextureLoaded("custom.png", isCustom = true))
        assertEquals("custom.png", state.textureLabel)
        assertTrue(state.isCustomTexture)
        assertEquals(ArSessionMode.Pure3DoF, state.sessionMode)
    }

    @Test
    fun fieldCaptureLifecycleCoversStartPackSendAndDismiss() {
        val summary = TelemetrySummary(frameCount = 90, durationSeconds = 3.0f, averageFps = 30.0f)
        var state = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)

        state = ArEngineReducer.reduce(state, ArEngineAction.CaptureStarted(1_000L, includesArCoreMp4 = false))
        assertTrue(state.isFieldCapturing)
        assertEquals(CapturePhase.Capturing(1_000L, includesArCoreMp4 = false), state.capturePhase)

        state = ArEngineReducer.reduce(state, ArEngineAction.CaptureStopRequested)
        assertFalse(state.isFieldCapturing)
        assertEquals(CapturePhase.Packing, state.capturePhase)

        state =
            ArEngineReducer.reduce(
                state,
                ArEngineAction.CapturePacked(
                    bundlePath = "/tmp/capture.zip",
                    fileName = "capture.zip",
                    fileSizeBytes = 2048L,
                    includesMp4 = false,
                    summary = summary,
                ),
            )
        val ready = state.capturePhase as CapturePhase.Ready
        assertEquals("capture.zip", ready.fileName)
        assertEquals(SendState.Idle, ready.sendState)

        state = ArEngineReducer.reduce(state, ArEngineAction.SendStarted)
        assertEquals(SendState.Uploading, (state.capturePhase as CapturePhase.Ready).sendState)

        state = ArEngineReducer.reduce(state, ArEngineAction.SendSucceeded("GitHub", "https://example.com/r/1"))
        assertEquals(
            SendState.Sent("GitHub", "https://example.com/r/1"),
            (state.capturePhase as CapturePhase.Ready).sendState,
        )

        state = ArEngineReducer.reduce(state, ArEngineAction.SendFailed("HTTP 403"))
        assertEquals(SendState.Failed("HTTP 403"), (state.capturePhase as CapturePhase.Ready).sendState)

        state = ArEngineReducer.reduce(state, ArEngineAction.DismissCaptureSheet)
        assertEquals(CapturePhase.Idle, state.capturePhase)
        assertNull(state.bannerMessage)
    }

    @Test
    fun fieldCaptureIsBlockedDuringReplayAndAbortsOnPause() {
        var replay = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)
        replay = ArEngineReducer.reduce(replay, ArEngineAction.StartReplayRequested("content://docs/walk.mp4"))
        val blocked = ArEngineReducer.reduce(replay, ArEngineAction.CaptureStarted(500L, includesArCoreMp4 = false))
        assertEquals(CapturePhase.Idle, blocked.capturePhase)

        var capturing = ArEngineReducer.reduce(ArEngineState(), ArEngineAction.LifecycleResumed)
        capturing = ArEngineReducer.reduce(capturing, ArEngineAction.CaptureStarted(500L, includesArCoreMp4 = true))
        assertTrue(capturing.isFieldCapturing)

        val paused = ArEngineReducer.reduce(capturing, ArEngineAction.LifecyclePaused)
        assertEquals(CapturePhase.Idle, paused.capturePhase)
        assertFalse(paused.isFieldCapturing)

        val failed = ArEngineReducer.reduce(capturing, ArEngineAction.CaptureFailed("Disk full"))
        assertEquals(CapturePhase.Idle, failed.capturePhase)
        assertEquals("Disk full", failed.bannerMessage)
    }
}
