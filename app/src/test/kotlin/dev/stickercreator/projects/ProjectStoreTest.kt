package dev.stickercreator.projects

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun store(max: Long = 100) = ProjectStore(folder.root, max)
    private fun input(size: Int) = ByteArray(size) { 1 }.inputStream()

    @Test fun createsReadsAndDeletes() {
        val store = store()
        val created = store.create(StickerType.STATIC, "foto ñ.png", "image/png", input(10))
        assertEquals(created, store.get(created.id))
        assertEquals("foto ñ.png", store.list().single().name)
        assertEquals(10L, created.source.length())
        assertTrue(store.delete(created.id))
        assertTrue(store.list().isEmpty())
    }

    @Test fun rejectedImportLeavesNothing() {
        val store = store(max = 5)
        assertThrows(FileTooLargeException::class.java) {
            store.create(StickerType.ANIMATED, "v", "video/mp4", input(6))
        }
        assertThrows(IOException::class.java) {
            store.create(StickerType.ANIMATED, "v", "video/mp4", input(0))
        }
        assertEquals(0, folder.root.list()!!.size)
    }

    @Test fun ignoresInvalidIdsAndPurgesLeftovers() {
        val store = store()
        assertNull(store.get("../x"))
        assertEquals(false, store.delete(".."))
        val leftover = File(folder.root, ".tmp-abc").apply { mkdirs() }
        store.purgeIncomplete()
        assertEquals(false, leftover.exists())
    }
}
