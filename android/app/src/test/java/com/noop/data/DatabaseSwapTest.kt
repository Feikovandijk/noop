package com.noop.data

import com.noop.data.DataBackup.SwapResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * The step of a restore that replaces the live store, under real file I/O.
 *
 * It used to copy, which kept three whole databases on disk at once and put a multi-gigabyte restore
 * out of reach of most phones. These pin that it moves instead, and that every way it can stop leaves
 * the previous data where it was.
 */
class DatabaseSwapTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var live: File
    private lateinit var staged: File
    private val liveWal get() = File(live.path + "-wal")
    private val rollback get() = DataBackup.rollbackFileFor(live)
    private val rollbackWal get() = File(rollback.path + "-wal")

    @Before fun setUp() {
        live = File(tmp.newFolder("databases"), "whoop.db").apply { writeText("old") }
        staged = File(tmp.newFolder("cache"), "import-extract.sqlite").apply { writeText("new") }
    }

    private fun assertOldStoreIntact() {
        assertEquals("old", live.readText())
        assertEquals("old-wal", liveWal.readText())
        assertFalse(rollback.exists())
        assertFalse(rollbackWal.exists())
    }

    /** Copy semantics, as when the two paths are on different filesystems. */
    private fun copyMove(from: File, to: File): Boolean {
        from.copyTo(to, overwrite = true)
        from.delete()
        return false
    }

    @Test fun `a swap installs the backup and leaves nothing behind`() {
        liveWal.writeText("old-wal")
        val r = DataBackup.swapInDatabase(staged, live, { error("a rename must not be re-verified") })
        assertEquals(SwapResult.Installed, r)
        assertEquals("new", live.readText())
        assertFalse("the old log must not be applied to the new store", liveWal.exists())
        assertFalse(staged.exists())
        assertFalse(rollback.exists())
        assertFalse(rollbackWal.exists())
    }

    @Test fun `a swap onto a fresh install works`() {
        live.delete()
        assertEquals(SwapResult.Installed, DataBackup.swapInDatabase(staged, live, { null }))
        assertEquals("new", live.readText())
    }

    @Test fun `running out of space puts the old store back with its log`() {
        liveWal.writeText("old-wal")
        val r = DataBackup.swapInDatabase(staged, live, { null }, move = { from, to ->
            if (from == staged) {
                to.writeText("half")
                throw IOException("write failed: ENOSPC (No space left on device)")
            }
            DataBackup.moveFile(from, to)
        })
        assertTrue((r as SwapResult.IoFailed).previousDataIntact)
        assertTrue(DataBackup.isOutOfSpace(r.cause))
        assertOldStoreIntact()
    }

    @Test fun `failing to set the old store aside leaves it in place`() {
        liveWal.writeText("old-wal")
        val r = DataBackup.swapInDatabase(staged, live, { null }, move = { _, _ -> throw IOException("no") })
        assertTrue((r as SwapResult.IoFailed).previousDataIntact)
        assertOldStoreIntact()
    }

    @Test fun `a copied file that fails its check is rolled back`() {
        liveWal.writeText("old-wal")
        val r = DataBackup.swapInDatabase(staged, live, { "Page 5 is never used" }, move = ::copyMove)
        assertEquals(SwapResult.CheckFailed("Page 5 is never used", previousDataIntact = true), r)
        assertOldStoreIntact()
    }

    @Test fun `a failed check on a fresh install leaves no store`() {
        live.delete()
        DataBackup.swapInDatabase(staged, live, { "bad" }, move = ::copyMove)
        assertFalse(live.exists())
    }

    @Test fun `when the rollback fails too the old store is kept and reported`() {
        val r = DataBackup.swapInDatabase(staged, live, { null }, move = { from, to ->
            if (from == live) DataBackup.moveFile(from, to) else throw IOException("dead disk")
        })
        assertFalse((r as SwapResult.IoFailed).previousDataIntact)
        assertEquals("old", rollback.readText())
    }

    @Test fun `a kill between the two moves is undone at the next open`() {
        live.renameTo(rollback)
        rollbackWal.writeText("old-wal")
        DataBackup.recoverInterruptedSwap(live)
        assertOldStoreIntact()
    }

    @Test fun `recovery never replaces a store that exists`() {
        rollback.writeText("older")
        DataBackup.recoverInterruptedSwap(live)
        assertEquals("old", live.readText())
    }

    @Test fun `retrying after a kill does not discard the only copy of the old store`() {
        live.renameTo(rollback)
        val r = DataBackup.swapInDatabase(staged, live, { "bad" }, move = ::copyMove)
        assertTrue((r as SwapResult.CheckFailed).previousDataIntact)
        assertEquals("old", live.readText())
    }

    @Test fun `a failed copy keeps the source and no partial target`() {
        val target = File(tmp.newFolder("full"), "sub").apply { mkdirs(); File(this, "x").writeText("x") }
        // A non-empty directory can be neither renamed onto nor overwritten.
        val failed = runCatching { DataBackup.moveFile(staged, target) }.exceptionOrNull()
        assertTrue(failed is IOException)
        assertEquals("new", staged.readText())
    }

    @Test fun `only storage errors are reported as storage errors`() {
        assertTrue(DataBackup.isOutOfSpace(IOException("x", IOException("No space left on device"))))
        assertFalse(DataBackup.isOutOfSpace(IOException("unexpected end of ZLIB input stream")))
        assertFalse(DataBackup.isOutOfSpace(IOException()))
    }
}
