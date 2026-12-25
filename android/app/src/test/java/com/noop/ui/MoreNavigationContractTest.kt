package com.noop.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Every link in the app, a More row and a bottom tab alike, goes through the one [open] call, whose Back
 * behaviour [BackNavigationTest] covers. The app used to have a second way that cleared the stack down to
 * Today, which made Back skip the screen a link was on; this keeps it from coming back.
 */
class MoreNavigationContractTest {

    /** Locate AppRoot.kt from Gradle, IDE, or repository-root test working directories. */
    private fun appRootSource(): File? {
        val userDir = File(System.getProperty("user.dir") ?: ".")
        return listOf(
            File(userDir, "src/main/java/com/noop/ui/AppRoot.kt"),
            File(userDir, "app/src/main/java/com/noop/ui/AppRoot.kt"),
            File(userDir, "android/app/src/main/java/com/noop/ui/AppRoot.kt"),
        ).firstOrNull { it.isFile }
    }

    @Test
    fun everyLinkUsesTheOneWayToOpenAScreen() {
        val sourceFile = appRootSource()
        assumeTrue("AppRoot.kt not reachable from ${System.getProperty("user.dir")}", sourceFile != null)
        val source = sourceFile!!.readText().replace(Regex("\\s+"), " ")

        assertTrue(source.contains("MoreScreen(onNavigate = { nav.open(it) })"))
        assertTrue(source.contains("MoreRow(dest = dest, onClick = { onNavigate(dest.route) })"))
        assertFalse("nothing may clear the stack", source.contains("popUpTo("))
        assertFalse("nothing may bypass open()", source.contains("nav.navigate("))
        assertTrue(
            "an undeclared argument makes open() treat every metric's detail as the same screen",
            source.contains("arguments = listOf(navArgument(\"key\")"),
        )
    }
}
