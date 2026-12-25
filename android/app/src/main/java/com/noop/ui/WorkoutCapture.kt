package com.noop.ui

import com.noop.ble.LiveState
import com.noop.data.HrSample
import com.noop.data.WhoopRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * What a workout keeps, and which heart-rate samples it is scored on. Pure, so the rules can be tested
 * without a ViewModel or a strap.
 */
object WorkoutCapture {

    /** Recompute the running Effort this often. It integrates every sample so far, so doing it each second
     *  made a long session cost more and more per second. */
    const val SCORE_EVERY_SAMPLES = 5

    /** Rewrite the durable snapshot this often: each write encodes the whole session. A process kill loses
     *  at most this many seconds of heart rate. */
    const val PERSIST_EVERY_SAMPLES = 10

    /** Share of the session's seconds the live capture must cover before stored strap data is not asked for. */
    const val FULL_COVERAGE = 0.9

    enum class Outcome { TOO_SHORT, SAVED_WITHOUT_HEART_RATE, SAVED }

    /** Only a session under a minute is dropped. One without heart rate still happened: it is kept with its
     *  duration (and route), and is scored once the strap's own history of those minutes arrives. */
    fun outcome(elapsedSeconds: Long, hrSamples: Int): Outcome = when {
        elapsedSeconds < WorkoutEditing.MIN_MANUAL_SPAN_SECONDS -> Outcome.TOO_SHORT
        hrSamples < 2 -> Outcome.SAVED_WITHOUT_HEART_RATE
        else -> Outcome.SAVED
    }

    /** True when stored samples may fill holes in the live capture. A paused session is left alone: only the
     *  total paused time is known, not when, so stored samples from a pause could not be told apart. */
    fun shouldBackfill(hrSamples: Int, elapsedSeconds: Long, pausedMs: Long): Boolean =
        pausedMs == 0L && elapsedSeconds > 0 && hrSamples < elapsedSeconds * FULL_COVERAGE

    /** One sample per second inside the session, the live [captured] reading winning over a [stored] one. */
    fun merge(
        captured: List<HrSample>, stored: List<HrSample>, startSec: Long, endSec: Long,
    ): List<HrSample> = WhoopRepository.mergeHrByTs(
        listOf(captured, stored.filter { it.ts in startSec..endSec }),
    )
}

/**
 * Keeps recording a workout's heart rate while no Activity exists.
 *
 * The samples live in the ViewModel, which Android destroys when the app is swiped away, while the
 * foreground service keeps the process, the strap link and the GPS route alive. Without this the route
 * carried on and the heart rate did not. The ViewModel hands its samples over in `onCleared` and takes them
 * back when the next one rehydrates. Main thread only.
 */
internal object WorkoutHandoff {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var startMs = 0L
    private val samples = ArrayList<HrSample>()

    fun begin(workout: AppViewModel.ActiveWorkout, deviceId: String, live: StateFlow<LiveState>) {
        clear()
        startMs = workout.startMs
        samples += workout.samples
        if (workout.pausedAtMs != null) return
        job = scope.launch {
            live.collect { state ->
                val bpm = state.heartRate ?: return@collect
                val ts = System.currentTimeMillis() / 1000
                if (samples.lastOrNull()?.ts != ts) samples += HrSample(deviceId = deviceId, ts = ts, bpm = bpm)
            }
        }
    }

    /** The samples held for the workout that began at [workoutStartMs]; empty for any other. */
    fun take(workoutStartMs: Long): List<HrSample> {
        val held = if (workoutStartMs == startMs) samples.toList() else emptyList()
        clear()
        return held
    }

    fun clear() {
        job?.cancel(); job = null
        samples.clear()
        startMs = 0L
    }
}
