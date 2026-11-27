package dev.stickercreator.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PackStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun le(value: Int, bytes: Int) = ByteArray(bytes) { (value ushr (8 * it)).toByte() }

    private fun sticker(side: Int = 512): ByteArray {
        val chunk = "VP8X".toByteArray() + le(10, 4) + ByteArray(4) + le(side - 1, 3) + le(side - 1, 3)
        return "RIFF".toByteArray() + le(chunk.size + 4, 4) + "WEBP".toByteArray() + chunk
    }

    @Test fun packLifecycle() {
        val store = PackStore(folder.root)
        val id = store.create("Gatos, ñ!", "yo").id
        assertNull(store.get(id)!!.animated)
        assertEquals(AddResult.INVALID, store.add(id, sticker(100)))
        repeat(3) { assertEquals(AddResult.ADDED, store.add(id, sticker())) }
        store.setTray(id, ByteArray(10))
        val pack = store.get(id)!!
        assertTrue(pack.ready)
        assertEquals(4, pack.version)
        val first = pack.stickers.first().name
        store.setEmojis(id, first, "😀 🐱, 🎉 🙈")
        assertEquals("😀,🐱,🎉", store.get(id)!!.emojis[first])
        store.removeSticker(id, pack.stickers.first().name)
        assertEquals(2, store.get(id)!!.stickers.size)
        assertTrue(!store.get(id)!!.tray.exists())
        assertNull(store.get("../x"))
        assertTrue(store.delete(id))
    }

    @Test fun limitsSize() {
        val store = PackStore(folder.root)
        val id = store.create("a", "b").id
        repeat(30) { store.add(id, sticker()) }
        assertEquals(AddResult.FULL, store.add(id, sticker()))
    }
}
