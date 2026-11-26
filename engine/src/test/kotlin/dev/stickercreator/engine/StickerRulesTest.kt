package dev.stickercreator.engine

import dev.stickercreator.engine.StickerRules.Problem
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StickerRulesTest {
    private fun le(value: Int, bytes: Int) = ByteArray(bytes) { (value ushr (8 * it)).toByte() }

    private fun chunk(tag: String, body: ByteArray) =
        tag.toByteArray() + le(body.size, 4) + body + ByteArray(body.size and 1)

    /** Contenedor mínimo: solo las cabeceras que lee el analizador. */
    private fun webp(side: Int, vararg frameMs: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(chunk("VP8X", ByteArray(4) + le(side - 1, 3) + le(side - 1, 3)))
        for (ms in frameMs) out.write(chunk("ANMF", ByteArray(12) + le(ms, 3) + ByteArray(1)))
        val body = "WEBP".toByteArray() + out.toByteArray()
        return "RIFF".toByteArray() + le(body.size, 4) + body
    }

    @Test fun acceptsValidAnimation() {
        assertEquals(emptySet<Problem>(), StickerRules.check(webp(512, 100, 100)))
    }

    @Test fun reportsSizeAndTiming() {
        assertEquals(
            setOf(Problem.WRONG_SIZE, Problem.TOO_LONG, Problem.FRAME_TOO_SHORT),
            StickerRules.check(webp(256, 10_000, 5)),
        )
    }

    @Test fun staticLimitIsSmaller() {
        val heavy = webp(512) + chunk("JUNK", ByteArray(StickerRules.MAX_STATIC_BYTES))
        assertEquals(setOf(Problem.TOO_HEAVY), StickerRules.check(heavy))
    }

    @Test fun rejectsGarbageAndTruncatedFiles() {
        assertNull(WebpInfo.parse(ByteArray(40)))
        assertNull(WebpInfo.parse(webp(512, 100).copyOf(35)))
    }
}
