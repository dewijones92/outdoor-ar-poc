@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.capture.CaptureBundleFormat
import com.dewijones.outdoorar.ar.capture.CaptureFacts
import com.dewijones.outdoorar.ar.capture.CaptureTextFile
import com.dewijones.outdoorar.ar.capture.DiagnosticsBundle
import com.dewijones.outdoorar.ar.capture.DiagnosticsEvent
import com.dewijones.outdoorar.ar.capture.DiagnosticsPartCodec
import com.dewijones.outdoorar.ar.capture.DiagnosticsRecorder
import com.dewijones.outdoorar.ar.capture.DiagnosticsSnapshot
import com.dewijones.outdoorar.ar.capture.DiagnosticsText
import com.dewijones.outdoorar.ar.capture.FrameRateMeter
import com.dewijones.outdoorar.ar.capture.MotionReading
import com.dewijones.outdoorar.ar.capture.ZipStoreWriter
import com.dewijones.outdoorar.ar.capture.ZipTimestamp
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.scene.ArScene
import kotlin.js.Date

@JsExport
class WebCompassReading(
    val isReference: Boolean,
    val heading: Double,
    val accuracy: Double,
)

@JsExport
class WebTextFile(
    val name: String,
    val text: String,
)

@JsExport
class WebRecordingPart(
    val startMs: Double,
    val endMs: Double,
    val frames: DoubleArray,
    val readings: DoubleArray,
    val eventTimes: DoubleArray,
    val eventTexts: Array<String>,
)

@JsExport
class WebDiagnosticsTexts {
    val timeLimit: String = DiagnosticsText.TIME_LIMIT
    val shared: String = DiagnosticsText.SHARED
    val shareCancelled: String = DiagnosticsText.SHARE_CANCELLED
    val saved: String = DiagnosticsText.SAVED
    val savedInstead: String = DiagnosticsText.SAVED_INSTEAD
    val packingFailed: String = DiagnosticsText.PACKING_FAILED
    val videoUnsupported: String = DiagnosticsText.VIDEO_UNSUPPORTED
    val unfinished: String = DiagnosticsText.UNFINISHED

    fun contents(withCameraVideo: Boolean): Array<String> = DiagnosticsText.contents(withCameraVideo).toTypedArray()

    fun size(bytes: Double): String = DiagnosticsText.size(bytes)

    fun withCopyNote(
        message: String,
        hasBeenShared: Boolean,
    ): String = DiagnosticsText.withCopyNote(message, hasBeenShared)
}

@JsExport
class WebCapture internal constructor(
    private val snapshot: DiagnosticsSnapshot,
    private val facts: CaptureFacts,
    private val scrub: (String) -> String,
) {
    val lengthText: String
        get() = DiagnosticsText.clock(snapshot.endMs - snapshot.startMs)

    fun metadataFile(
        note: String,
        cameraVideoName: String?,
    ): WebTextFile =
        DiagnosticsBundle
            .metadataFile(
                snapshot = snapshot,
                build = facts.buildInfo(),
                browser = facts.browserInfo(cameraVideoName),
                userNote = scrub(note.trim()),
            ).toWeb()

    fun dataFiles(): Array<WebTextFile> =
        DiagnosticsBundle.dataFiles(snapshot, facts.buildInfo()).map { it.toWeb() }.toTypedArray()

    fun wholePart(): WebRecordingPart = snapshot.toWebPart()

    fun fileName(nowMs: Double): String = CaptureBundleFormat.fileName(utcStamp(nowMs), facts.buildInfo().gitSha)
}

internal fun utcStamp(nowMs: Double): String {
    val now = Date(nowMs)
    val day = digits(now.getUTCFullYear(), now.getUTCMonth() + 1, now.getUTCDate())
    val time = digits(now.getUTCHours(), now.getUTCMinutes(), now.getUTCSeconds())
    return "${day}_$time"
}

private fun digits(
    first: Int,
    second: Int,
    third: Int,
): String = listOf(first, second, third).joinToString("") { it.toString().padStart(2, '0') }

private fun CaptureTextFile.toWeb(): WebTextFile = WebTextFile(name = name, text = text)

private fun DiagnosticsSnapshot.toWebPart(): WebRecordingPart =
    WebRecordingPart(
        startMs = startMs,
        endMs = endMs,
        frames = DiagnosticsPartCodec.framesToNumbers(frames),
        readings = DiagnosticsPartCodec.readingsToNumbers(readings),
        eventTimes = events.map { it.atMs }.toDoubleArray(),
        eventTexts = events.flatMap { listOf(it.kind, it.detail) }.toTypedArray(),
    )

@JsExport
class WebZip(nowMs: Double) {
    private val writer = ZipStoreWriter(localTimestamp(Date(nowMs)))

    fun header(
        name: String,
        data: ByteArray,
    ): ByteArray = writer.header(name, data)

    fun ending(): ByteArray = writer.ending()
}

private fun localTimestamp(date: Date): ZipTimestamp =
    ZipTimestamp(
        year = date.getFullYear(),
        month = date.getMonth() + 1,
        day = date.getDate(),
        hour = date.getHours(),
        minute = date.getMinutes(),
        second = date.getSeconds(),
    )

@JsExport
class WebDiagnostics(
    version: String,
    commit: String,
    builtAt: String,
) {
    private val recorder = DiagnosticsRecorder()
    private val meter = FrameRateMeter()
    private val facts = CaptureFacts()
    private var scene: ArScene? = null

    init {
        facts.put(CaptureFacts.APP, CaptureFacts.VERSION, version)
        facts.put(CaptureFacts.APP, CaptureFacts.COMMIT, commit)
        facts.put(CaptureFacts.APP, CaptureFacts.BUILT_AT, builtAt)
    }

    fun fact(
        group: String,
        name: String,
        value: String,
    ) = facts.put(group, name, recorder.scrub(value))

    fun factList(): Array<String> = facts.toFlatList().toTypedArray()

    fun eulerReading(
        alpha: Double,
        beta: Double,
        gamma: Double,
        eventMs: Double,
        arrivalMs: Double,
        screenAngle: Int,
        compass: WebCompassReading?,
    ) = recorder.addReading(
        MotionReading.Euler(
            eventMs = eventMs,
            arrivalMs = arrivalMs,
            screenAngle = screenAngle,
            alpha = PreciseDegrees(alpha),
            beta = PreciseDegrees(beta),
            gamma = PreciseDegrees(gamma),
            isCompassReferenced = compass?.isReference == true,
            compassHeading = compass?.heading?.let(::degreesOrNull),
            compassAccuracy = compass?.accuracy?.let(::degreesOrNull),
        ),
    )

    fun quaternionReading(
        x: Double,
        y: Double,
        z: Double,
        w: Double,
        eventMs: Double,
        arrivalMs: Double,
        screenAngle: Int,
    ) {
        val rotation =
            UnitQuaternion.fromComponentsOrNull(x.toFloat(), y.toFloat(), z.toFloat(), w.toFloat()) ?: return
        recorder.addReading(
            MotionReading.Quaternion(
                eventMs = eventMs,
                arrivalMs = arrivalMs,
                screenAngle = screenAngle,
                rotation = rotation,
            ),
        )
    }

    fun frame(
        engine: WebEngine,
        nowMs: Double,
    ) {
        val report = meter.add(nowMs)
        recorder.addFrame(engine.diagnosticsFrame(nowMs, meter.lastFrameMs))
        report?.let { event(nowMs, "frame-rate", "${it.summary} ${engine.pictureSummary(nowMs)}") }
        noteScene(engine.activeScene())
    }

    fun framesPaused() = meter.pause()

    fun event(
        atMs: Double,
        kind: String,
        detail: String,
    ) = recorder.addEvent(DiagnosticsEvent(atMs = atMs, kind = kind, detail = detail))

    fun locationFix(
        latitude: Double,
        longitude: Double,
        altitude: Double,
        accuracy: Double,
        ageMs: Double,
        atMs: Double,
    ) {
        val place = geoOriginOrNull(latitude, longitude, altitude, accuracy) ?: return
        recorder.addLocation(place, ageMs, atMs)
    }

    fun start(nowMs: Double) = recorder.startRecording(nowMs)

    fun stop(nowMs: Double): WebCapture? = recorder.stopRecording(nowMs)?.let(::captureOf)

    fun lastMinute(nowMs: Double): WebCapture = captureOf(recorder.lastMinute(nowMs))

    fun isRecording(): Boolean = recorder.isRecording

    fun isAtTimeLimit(nowMs: Double): Boolean = recorder.isAtTimeLimit(nowMs)

    fun elapsedText(nowMs: Double): String = DiagnosticsText.clock(recorder.elapsedMs(nowMs))

    fun nextPart(nowMs: Double): WebRecordingPart? = recorder.nextPart(nowMs)?.toWebPart()

    private fun captureOf(snapshot: DiagnosticsSnapshot): WebCapture {
        if (recorder.droppedCount > 0) fact("recording", "itemsDropped", recorder.droppedCount.toString())
        return WebCapture(snapshot, CaptureFacts.fromFlatList(facts.toFlatList()), recorder::scrub)
    }

    private fun noteScene(current: ArScene?) {
        if (current === scene) return
        scene = current
        current?.origin?.let(recorder::rememberPlace)
        facts.put(DiagnosticsBundle.SCENE_FACTS, DiagnosticsBundle.SCENE_ID_FACT, current?.id?.value.orEmpty())
        facts.put(
            DiagnosticsBundle.SCENE_FACTS,
            DiagnosticsBundle.SCENE_OBJECTS_FACT,
            (current?.objects?.size ?: 0).toString(),
        )
    }

    private fun degreesOrNull(value: Double): PreciseDegrees? = if (value.isNaN()) null else PreciseDegrees(value)
}

@JsExport
fun restoreCapture(
    parts: Array<WebRecordingPart>,
    facts: Array<String>,
): WebCapture? {
    val snapshot =
        DiagnosticsSnapshot.joined(
            parts.map { part ->
                DiagnosticsSnapshot(
                    startMs = part.startMs,
                    endMs = part.endMs,
                    frames = DiagnosticsPartCodec.framesFromNumbers(part.frames),
                    readings = DiagnosticsPartCodec.readingsFromNumbers(part.readings),
                    events =
                        part.eventTexts.toList().chunked(2).mapIndexed { index, (kind, detail) ->
                            DiagnosticsEvent(atMs = part.eventTimes[index], kind = kind, detail = detail)
                        },
                )
            },
        ) ?: return null
    val scrubber = DiagnosticsRecorder()
    return WebCapture(snapshot, CaptureFacts.fromFlatList(facts.toList()), scrubber::scrub)
}
