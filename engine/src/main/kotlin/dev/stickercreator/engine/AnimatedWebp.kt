package dev.stickercreator.engine

import java.io.ByteArrayOutputStream

/**
 * Une cuadros WebP estáticos en un WebP animado (contenedor RIFF), sin recomprimirlos.
 * Cada cuadro cubre todo el lienzo y reemplaza al anterior.
 */
class AnimatedWebpBuilder(private val width: Int, private val height: Int) {
    private val frames = ByteArrayOutputStream()
    var frameCount = 0
        private set

    /** Tamaño que tendría el archivo con los cuadros agregados hasta ahora. */
    val size: Int get() = HEADER_BYTES + frames.size()

    fun add(staticWebp: ByteArray, durationMs: Int) {
        require(durationMs in StickerRules.MIN_FRAME_MS..0xffffff)
        val info = requireNotNull(WebpInfo.parse(staticWebp)) { "Cuadro WebP inválido" }
        require(!info.animated && info.width == width && info.height == height)
        val data = ByteArrayOutputStream()
        var pos = 12
        while (pos + 8 <= staticWebp.size) {
            var length = 0
            for (i in 0 until 4) length = length or ((staticWebp[pos + 4 + i].toInt() and 0xff) shl (8 * i))
            val padded = length + (length and 1)
            val tag = String(staticWebp, pos, 4, Charsets.US_ASCII)
            if (tag == "ALPH" || tag == "VP8 " || tag == "VP8L") {
                data.write(staticWebp, pos, 8 + length)
                if (length and 1 == 1) data.write(0)
            }
            pos += 8 + padded
        }
        require(data.size() > 0) { "Cuadro sin imagen" }
        val body = ByteArrayOutputStream()
        body.le(0, 3); body.le(0, 3)
        body.le(width - 1, 3); body.le(height - 1, 3)
        body.le(durationMs, 3)
        body.write(NO_BLEND)
        data.writeTo(body)
        frames.chunk("ANMF", body.toByteArray())
        frameCount++
    }

    fun build(): ByteArray {
        require(frameCount >= 2) { "Una animación necesita al menos 2 cuadros" }
        val out = ByteArrayOutputStream(size)
        out.write("RIFF".toByteArray()); out.le(size - 8, 4); out.write("WEBP".toByteArray())
        val vp8x = ByteArrayOutputStream()
        vp8x.le(ANIMATION or ALPHA, 4); vp8x.le(width - 1, 3); vp8x.le(height - 1, 3)
        out.chunk("VP8X", vp8x.toByteArray())
        out.chunk("ANIM", ByteArray(6)) // fondo transparente, repetición infinita
        frames.writeTo(out)
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.le(value: Int, bytes: Int) {
        for (i in 0 until bytes) write((value ushr (8 * i)) and 0xff)
    }

    private fun ByteArrayOutputStream.chunk(tag: String, body: ByteArray) {
        write(tag.toByteArray()); le(body.size, 4); write(body)
        if (body.size and 1 == 1) write(0)
    }

    private companion object {
        const val HEADER_BYTES = 12 + 18 + 14
        const val ANIMATION = 0x02
        const val ALPHA = 0x10
        const val NO_BLEND = 0x02
    }
}
