package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bottom bar and the More page together reach every destination, each in exactly one place. */
class BottomBarTabsTest {

    @Test
    fun noBarTabIsAlsoListedOnTheMorePage() {
        val onMore = drawerGroups.flatMap { it.items }.toSet()
        val both = barTabs.map { it.dest }.filter { it in onMore }
        assertTrue("a bar tab must not also appear on the More page, found $both", both.isEmpty())
    }

    @Test
    fun workoutsHasItsOwnTab() {
        assertEquals(
            listOf(Destination.Today, Destination.Trends, Destination.Sleep, Destination.Workouts),
            barTabs.map { it.dest },
        )
    }

    @Test
    fun noDestinationIsListedTwiceOnTheMorePage() {
        val items = drawerGroups.flatMap { it.items }
        assertEquals(items.distinct().size, items.size)
    }

    @Test
    fun everyTabHasALabelResource() {
        assertTrue(barTabs.all { it.labelRes != 0 })
    }

    /** The tabs are the only pages without a back arrow. */
    @Test
    fun onlyTheTabsAndMoreHaveNoBackArrow() {
        barTabs.forEach { assertTrue(isTabRoute(it.dest.route)) }
        assertTrue(isTabRoute(Destination.More.route))
        drawerGroups.flatMap { it.items }.forEach { assertFalse(it.route, isTabRoute(it.route)) }
    }
}
