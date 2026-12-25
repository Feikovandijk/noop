package com.noop.ui

import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Back goes to the screen you came from, not to Today. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackNavigationTest {

    private lateinit var nav: NavHostController

    @Before
    fun setUp() {
        nav = NavHostController(RuntimeEnvironment.getApplication())
        nav.navigatorProvider.addNavigator(ComposeNavigator())
        nav.graph = nav.createGraph(startDestination = "today") {
            for (r in listOf("today", "trends", "sleep", "more", "settings", "devices")) {
                composable(r) { }
            }
            composable(
                Destination.VitalSignsDetail.route,
                arguments = listOf(navArgument("key") { type = NavType.StringType }),
            ) { }
        }
    }

    private val here: String?
        get() = nav.currentBackStackEntry?.let { e ->
            e.arguments?.getString("key")?.let { "vital_detail/$it" } ?: e.destination.route
        }

    @Test
    fun backRetracesEveryScreen() {
        listOf("more", "settings", "devices").forEach { nav.open(it) }
        nav.popBackStack()
        assertEquals("settings", here)
        nav.popBackStack()
        assertEquals("more", here)
        nav.popBackStack()
        assertEquals("today", here)
    }

    /** A link into a tab used to clear the screen it was on. */
    @Test
    fun aLinkToATabCanBeUndone() {
        nav.open("more")
        nav.open("vital_detail/hrv")
        nav.open("sleep")
        nav.popBackStack()
        assertEquals("vital_detail/hrv", here)
    }

    @Test
    fun switchingTabsDoesNotPileUpHistory() {
        listOf("trends", "sleep", "trends", "today").forEach { nav.open(it) }
        assertEquals("today", here)
        assertFalse(nav.previousBackStackEntry != null)
    }

    @Test
    fun differentMetricsAreDifferentScreens() {
        nav.open("vital_detail/hrv")
        nav.open("vital_detail/rhr")
        assertEquals("vital_detail/rhr", here)
        nav.popBackStack()
        assertEquals("vital_detail/hrv", here)
    }
}
