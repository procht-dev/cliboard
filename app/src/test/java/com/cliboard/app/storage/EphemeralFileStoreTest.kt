package com.cliboard.app.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EphemeralFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writeBytesAtomic creates nomedia guard and leaves no temp residue`() {
        val store = EphemeralFileStore(tempFolder.root)
        val payload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val stored = store.writeBytesAtomic("snap-1.png", payload)

        assertTrue(stored.file.exists())
        assertEquals(payload.size.toLong(), stored.sizeBytes)
        assertArrayEquals(payload, stored.file.readBytes())
        assertTrue(File(store.ephemeralDir, EphemeralFileStore.NO_MEDIA_FILE_NAME).exists())

        val leftoverTemps = store.ephemeralDir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue("Expected zero temp files, found $leftoverTemps", leftoverTemps.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `resolveFile rejects parent directory traversal`() {
        val store = EphemeralFileStore(tempFolder.root)
        store.resolveFile("../escape.png")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `writeBytesAtomic rejects nested path separators`() {
        val store = EphemeralFileStore(tempFolder.root)
        store.writeBytesAtomic("nested/snap.png", byteArrayOf(1))
    }

    @Test
    fun `deleteOrphanFiles deletes untracked files while preserving tracked files and nomedia`() {
        val store = EphemeralFileStore(tempFolder.root)
        val kept = store.writeBytesAtomic("tracked.png", byteArrayOf(1, 2, 3))
        val orphan = store.writeBytesAtomic("orphan.png", byteArrayOf(4, 5, 6))

        val deleted = store.deleteOrphanFiles(trackedFileNames = setOf("tracked.png"))

        assertEquals(1, deleted)
        assertTrue(kept.file.exists())
        assertFalse(orphan.file.exists())
        assertTrue(File(store.ephemeralDir, EphemeralFileStore.NO_MEDIA_FILE_NAME).exists())
    }
}
