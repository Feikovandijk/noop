package com.noop.ui

import com.noop.data.HrSample
import com.noop.ui.WorkoutCapture.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutCaptureTest {

    private fun hr(ts: Long, bpm: Int) = HrSample(deviceId = "my-whoop", ts = ts, bpm = bpm)

    /** The bug: a workout without live heart rate used to vanish when it was ended. */
    @Test
    fun aWorkoutWithoutHeartRateIsKept() {
        assertEquals(Outcome.SAVED_WITHOUT_HEART_RATE, WorkoutCapture.outcome(elapsedSeconds = 1800, hrSamples = 0))
        assertEquals(Outcome.SAVED_WITHOUT_HEART_RATE, WorkoutCapture.outcome(elapsedSeconds = 1800, hrSamples = 1))
        assertEquals(Outcome.SAVED, WorkoutCapture.outcome(elapsedSeconds = 1800, hrSamples = 2))
    }

    @Test
    fun onlyASessionUnderAMinuteIsDropped() {
        assertEquals(Outcome.TOO_SHORT, WorkoutCapture.outcome(elapsedSeconds = 59, hrSamples = 59))
        assertEquals(Outcome.SAVED, WorkoutCapture.outcome(elapsedSeconds = 60, hrSamples = 60))
    }

    @Test
    fun storedReadingsAreAskedForOnlyWhenTheCaptureHasHoles() {
        assertTrue(WorkoutCapture.shouldBackfill(hrSamples = 300, elapsedSeconds = 600, pausedMs = 0))
        assertFalse(WorkoutCapture.shouldBackfill(hrSamples = 590, elapsedSeconds = 600, pausedMs = 0))
        assertFalse(WorkoutCapture.shouldBackfill(hrSamples = 300, elapsedSeconds = 600, pausedMs = 60_000))
    }

    @Test
    fun mergeFillsHolesKeepsTheLiveReadingAndStaysInsideTheSession() {
        val merged = WorkoutCapture.merge(
            captured = listOf(hr(100, 120), hr(102, 122)),
            stored = listOf(hr(99, 60), hr(100, 80), hr(101, 121), hr(103, 61)),
            startSec = 100, endSec = 102,
        )
        assertEquals(listOf(100L to 120, 101L to 121, 102L to 122), merged.map { it.ts to it.bpm })
    }
}
