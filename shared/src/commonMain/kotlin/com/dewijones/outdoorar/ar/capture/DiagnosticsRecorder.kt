package com.dewijones.outdoorar.ar.capture

import com.dewijones.outdoorar.ar.scene.GeoOrigin

data class DiagnosticsLimits(
    val rollingMs: Double = 60_000.0,
    val maxRecordingMs: Double = 300_000.0,
    val maxFrames: Int = 36_000,
    val maxReadings: Int = 60_000,
    val maxEvents: Int = 12_000,
    val maxDetailLength: Int = 1_000,
)

class DiagnosticsRecorder(private val limits: DiagnosticsLimits = DiagnosticsLimits()) {
    private val frames = BoundedBuffer<DiagnosticsFrame>(limits.maxFrames)
    private val readings = BoundedBuffer<MotionReading>(limits.maxReadings)
    private val events = BoundedBuffer<DiagnosticsEvent>(limits.maxEvents)
    private val scrubber = CoordinateScrubber()
    private val trail = LocationTrail(scrubber)
    private var recording: OpenRecording? = null

    val isRecording: Boolean
        get() = recording != null

    val droppedCount: Int
        get() = frames.droppedCount + readings.droppedCount + events.droppedCount

    fun addFrame(frame: DiagnosticsFrame) {
        val keepFrom = keepFromMs(frame.atMs)
        frames.forgetWhile { it.atMs < keepFrom }
        frames.add(frame)
    }

    fun addReading(reading: MotionReading) {
        val keepFrom = keepFromMs(reading.arrivalMs)
        readings.forgetWhile { it.arrivalMs < keepFrom }
        readings.add(reading)
    }

    fun addEvent(event: DiagnosticsEvent) {
        val keepFrom = keepFromMs(event.atMs)
        events.forgetWhile { it.atMs < keepFrom }
        events.add(event.copy(detail = scrubber.scrub(event.detail.take(limits.maxDetailLength))))
    }

    fun addLocation(
        place: GeoOrigin,
        ageMs: Double,
        atMs: Double,
    ) = addEvent(DiagnosticsEvent(atMs = atMs, kind = "location", detail = trail.describe(place, ageMs)))

    fun rememberPlace(place: GeoOrigin) = scrubber.remember(place)

    fun scrub(text: String): String = scrubber.scrub(text)

    fun startRecording(nowMs: Double) {
        recording =
            OpenRecording(
                startMs = nowMs,
                partStartMs = nowMs,
                framesSeen = frames.addedCount,
                readingsSeen = readings.addedCount,
                eventsSeen = events.addedCount,
            )
    }

    fun stopRecording(nowMs: Double): DiagnosticsSnapshot? {
        val open = recording ?: return null
        recording = null
        return between(open.startMs, nowMs)
    }

    fun elapsedMs(nowMs: Double): Double = recording?.let { (nowMs - it.startMs).coerceAtLeast(0.0) } ?: 0.0

    fun isAtTimeLimit(nowMs: Double): Boolean = elapsedMs(nowMs) >= limits.maxRecordingMs

    fun lastMinute(nowMs: Double): DiagnosticsSnapshot =
        between((nowMs - limits.rollingMs).coerceAtLeast(0.0), nowMs)

    fun nextPart(nowMs: Double): DiagnosticsSnapshot? {
        val open = recording ?: return null
        val part =
            DiagnosticsSnapshot(
                startMs = open.partStartMs,
                endMs = nowMs,
                frames = frames.addedSince(open.framesSeen),
                readings = readings.addedSince(open.readingsSeen),
                events = scrubbed(events.addedSince(open.eventsSeen)),
            )
        recording =
            open.copy(
                partStartMs = nowMs,
                framesSeen = frames.addedCount,
                readingsSeen = readings.addedCount,
                eventsSeen = events.addedCount,
            )
        return part
    }

    private fun between(
        startMs: Double,
        endMs: Double,
    ): DiagnosticsSnapshot =
        DiagnosticsSnapshot(
            startMs = startMs,
            endMs = endMs,
            frames = frames.toList().filter { it.atMs >= startMs },
            readings = readings.toList().filter { it.arrivalMs >= startMs },
            events = scrubbed(events.toList().filter { it.atMs >= startMs }),
        )

    private fun scrubbed(list: List<DiagnosticsEvent>): List<DiagnosticsEvent> =
        list.map { event -> event.copy(detail = scrubber.scrub(event.detail)) }

    private fun keepFromMs(nowMs: Double): Double = minOf(nowMs - limits.rollingMs, recording?.startMs ?: nowMs)

    private data class OpenRecording(
        val startMs: Double,
        val partStartMs: Double,
        val framesSeen: Int,
        val readingsSeen: Int,
        val eventsSeen: Int,
    )
}
