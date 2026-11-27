package dev.stickercreator.engine

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EditingTest {
    private fun le(value: Int, bytes: Int) = ByteArray(bytes) { (value ushr (8 * it)).toByte() }

    /** Cabecera VP8L mínima de 512x512 seguida de relleno. */
    private fun frame(size: Int): ByteArray {
        val bits = 511 or (511 shl 14)
        val body = byteArrayOf(0x2f) + le(bits, 4) + ByteArray(size)
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray()); out.write(le(12 + body.size + (body.size and 1), 4))
        out.write("WEBPVP8L".toByteArray()); out.write(le(body.size, 4)); out.write(body)
        if (body.size and 1 == 1) out.write(0)
        return out.toByteArray()
    }

    @Test fun buildsValidAnimationWithExactDuration() {
        val result = AnimationEncoder.encode(3000) { _, _ -> frame(100) }
        assertNotNull(result)
        val info = WebpInfo.parse(result!!.webp)!!
        assertEquals(3000, info.durationMs)
        assertEquals(36, info.frameDurationsMs.size)
        assertEquals(emptySet<StickerRules.Problem>(), StickerRules.check(result.webp))
    }

    @Test fun lowersSettingsUntilItFits() {
        val result = AnimationEncoder.encode(10_000) { _, quality -> frame(quality * 200) }!!
        assert(result.webp.size <= StickerRules.MAX_ANIMATED_BYTES)
        assert(result.setting.quality < 75)
        assertNull(AnimationEncoder.encode(10_000) { _, _ -> frame(50_000) })
    }

    @Test fun erasesOnlyConnectedColour() {
        val w = -1; val k = -16777216
        val pixels = intArrayOf(w, k, w, w, k, w)
        PixelOps.eraseConnected(pixels, 3, 2, 0, 0, 10)
        assertEquals(listOf(0, k, w, 0, k, w), pixels.toList())
    }

    @Test fun outlinesAroundOpaquePixels() {
        val pixels = IntArray(25).also { it[12] = -65536 }
        PixelOps.addOutline(pixels, 5, 5, 1)
        assertEquals(-65536, pixels[12])
        assertEquals(-1, pixels[11])
        assertEquals(0, pixels[0 + 2])
    }
}
