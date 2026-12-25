package com.dewijones.outdoorar.ar.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DiagnosticsTextTest {
    @Test
    fun theClockAndTheSizeReadLikePeopleWriteThem() {
        assertEquals("0:00", DiagnosticsText.clock(-5.0))
        assertEquals("0:07", DiagnosticsText.clock(7_900.0))
        assertEquals("4:59", DiagnosticsText.clock(299_999.0))
        assertEquals("1 KB", DiagnosticsText.size(12.0))
        assertEquals("345 KB", DiagnosticsText.size(345_100.0))
        assertEquals("2.3 MB", DiagnosticsText.size(2_345_678.0))
    }

    @Test
    fun theContentsMentionTheCameraOnlyWhenItWasRecorded() {
        assertEquals(4, DiagnosticsText.contents(withCameraVideo = false).size)
        assertEquals(5, DiagnosticsText.contents(withCameraVideo = true).size)
    }

    @Test
    fun theAppSaysItKeepsItsCopyOnlyUntilTheRecordingHasBeenShared() {
        assertEquals(
            "Not shared. The app keeps its copy until you delete it or record again.",
            DiagnosticsText.withCopyNote(DiagnosticsText.SHARE_CANCELLED, hasBeenShared = false),
        )
        assertEquals(
            "Shared. The app keeps no copy once you close this.",
            DiagnosticsText.withCopyNote(DiagnosticsText.SHARED, hasBeenShared = true),
        )
    }

    @Test
    fun theFrameMeterReportsOnceASecondWithTheLongestFrame() {
        val meter = FrameRateMeter()
        assertNull(meter.add(0.0))
        repeat(9) { index -> assertNull(meter.add((index + 1) * 100.0)) }

        val report = assertNotNull(meter.add(1_000.0))

        assertEquals(10.0, report.framesPerSecond, 1e-6)
        assertEquals(100.0, report.longestMs, 1e-6)
        assertEquals(10, report.longFrames)
        assertEquals("fps=10.0 longest_ms=100.0 long_frames=10", report.summary)
        meter.pause()
        assertNull(meter.add(9_000.0))
        assertEquals(0.0, meter.lastFrameMs)
    }
}
