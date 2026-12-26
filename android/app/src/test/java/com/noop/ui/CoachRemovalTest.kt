package com.noop.ui

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoachRemovalTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private fun file(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun `the saved key and brief go, other settings stay`() {
        file("noop_ai_secure_prefs").edit().putString("api_key", "secret").commit()
        file("noop_coach_brief").edit().putBoolean("coachBrief.enabled", true).commit()
        file("noop_widget").edit().putString("coachBriefText", "brief").putString("other", "kept").commit()
        NoopPrefs.of(context).edit().remove("noop.coachRemoved")
            .putString("noop.coachSystemPrompt", "x").putBoolean("noop.zoneCoaching", true).commit()

        // WorkManager is not started in unit tests, which also covers it failing: the key must go regardless.
        CoachRemoval.run(context)

        assertTrue(file("noop_ai_secure_prefs").all.isEmpty())
        assertTrue(file("noop_coach_brief").all.isEmpty())
        assertFalse(file("noop_widget").contains("coachBriefText"))
        assertTrue(file("noop_widget").contains("other"))
        assertFalse(NoopPrefs.of(context).contains("noop.coachSystemPrompt"))
        assertTrue(NoopPrefs.of(context).contains("noop.zoneCoaching"))
    }
}
