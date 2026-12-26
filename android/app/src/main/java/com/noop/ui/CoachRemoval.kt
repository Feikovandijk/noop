package com.noop.ui

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager

/**
 * Clears what the removed AI Coach left on the phone of someone updating from a version that had it: the
 * daily brief job, its notifications and the saved provider key, which no screen can remove any more.
 *
 * A saved conversation is left in the database, where backups expect the table to be.
 */
internal object CoachRemoval {
    private const val KEY_DONE = "noop.coachRemoved"

    fun run(context: Context) {
        val prefs = NoopPrefs.of(context)
        if (prefs.getBoolean(KEY_DONE, false)) return
        // Kept apart from the rest, so a WorkManager hiccup cannot leave the key behind.
        val jobGone = runCatching {
            WorkManager.getInstance(context).cancelUniqueWork("noop_coach_brief_daily")
        }.isSuccess
        NotificationManagerCompat.from(context).apply {
            cancel(4213)
            cancel(4214)
            deleteNotificationChannel("noop_coach_brief")
        }
        val keyGone = context.deleteSharedPreferences("noop_ai_secure_prefs")
        context.deleteSharedPreferences("noop_coach_brief")
        context.getSharedPreferences("noop_widget", Context.MODE_PRIVATE).edit()
            .remove("coachBriefText").remove("coachBriefDateMs").apply()
        val edit = prefs.edit()
        prefs.all.keys.filter { it.startsWith("noop.coach") }.forEach { edit.remove(it) }
        // Only finished once the job and the key are really gone; otherwise the next launch tries again.
        if (jobGone && keyGone) edit.putBoolean(KEY_DONE, true)
        edit.apply()
    }
}
