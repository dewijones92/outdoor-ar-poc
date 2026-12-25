package com.dewijones.outdoorar.ar.capture

data class TelemetrySnapshot(
    val samples: List<CaptureFrameSample>,
    val summary: TelemetrySummary,
)

class TelemetryRecorder(maxSamples: Int = MAX_SAMPLES) {
    private val lock = Any()
    private val samples = BoundedBuffer<CaptureFrameSample>(maxSamples)
    private var recording = false

    fun start() =
        synchronized(lock) {
            samples.clear()
            recording = true
        }

    fun isRecording(): Boolean = synchronized(lock) { recording }

    fun record(sample: CaptureFrameSample) =
        synchronized(lock) {
            if (!recording) return
            // Skip duplicate camera timestamps emitted when a 60Hz GL render loop polls a 30Hz ARCore feed.
            if (CaptureTelemetry.isRepeatOf(samples.newestOrNull(), sample)) return
            samples.add(sample)
        }

    fun stopAndSnapshot(): TelemetrySnapshot =
        synchronized(lock) {
            recording = false
            val copied = samples.toList()
            TelemetrySnapshot(
                samples = copied,
                summary = CaptureTelemetry.computeSummary(copied),
            )
        }

    fun reset() =
        synchronized(lock) {
            recording = false
            samples.clear()
        }

    companion object {
        const val MAX_SAMPLES = 18_000
    }
}
