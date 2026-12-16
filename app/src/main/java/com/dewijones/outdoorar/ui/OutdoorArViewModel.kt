package com.dewijones.outdoorar.ui

import androidx.lifecycle.ViewModel
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineReducer
import com.dewijones.outdoorar.ar.state.ArEngineState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

class OutdoorArViewModel : ViewModel() {
    val stateRef: AtomicReference<ArEngineState> = AtomicReference(ArEngineState())

    private val _engineState = MutableStateFlow(stateRef.get())
    val engineState: StateFlow<ArEngineState> = _engineState.asStateFlow()

    private val _pendingArchive = MutableStateFlow<PendingCaptureArchive?>(null)
    val pendingArchive: StateFlow<PendingCaptureArchive?> = _pendingArchive.asStateFlow()

    private val _captureNote = MutableStateFlow("")
    val captureNote: StateFlow<String> = _captureNote.asStateFlow()

    var yawNudge: Degrees = Degrees.ZERO
        private set

    var customTextureUriString: String? = null
        private set

    fun dispatch(
        action: ArEngineAction,
        onTransition: (before: ArEngineState, action: ArEngineAction, after: ArEngineState) -> Unit = { _, _, _ -> },
    ): ArEngineState {
        var previous = stateRef.get()
        val next =
            stateRef.updateAndGet { current ->
                previous = current
                ArEngineReducer.reduce(current, action)
            }
        _engineState.value = next
        onTransition(previous, action, next)
        return next
    }

    fun updateYawNudge(nudge: Degrees) {
        yawNudge = nudge.normalizedSigned()
    }

    fun setCustomTextureUri(uriString: String?) {
        customTextureUriString = uriString
    }

    fun setPendingArchive(archive: PendingCaptureArchive?) {
        _pendingArchive.value = archive
    }

    fun setCaptureNote(note: String) {
        _captureNote.value = note
    }
}
