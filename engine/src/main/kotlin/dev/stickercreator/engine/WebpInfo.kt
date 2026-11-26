package dev.stickercreator.engine

/** Datos de un archivo WebP necesarios para validar un sticker. */
data class WebpInfo(
    val width: Int,
    val height: Int,
    val frameDurationsMs: List<Int>,
) {
    val animated: Boolean get() = frameDurationsMs.isNotEmpty()
    val durationMs: Int get() = frameDurationsMs.sum()

    companion object {
        /** Devuelve null si el contenedor no es un WebP legible o está truncado. */
        fun parse(data: ByteArray): WebpInfo? {
            if (data.size < 12 || tag(data, 0) != "RIFF" || tag(data, 8) != "WEBP") return null
            val riffSize = le(data, 4, 4)
            if (riffSize < 4 || riffSize > data.size - 8) return null
            var width = 0
            var height = 0
            val frames = mutableListOf<Int>()
            var pos = 12
            while (pos + 8 <= data.size) {
                val size = le(data, pos + 4, 4)
                val body = pos + 8
                if (size < 0 || size > data.size - body) return null
                when (tag(data, pos)) {
                    "VP8X" -> if (size >= 10) {
                        width = le(data, body + 4, 3) + 1
                        height = le(data, body + 7, 3) + 1
                    }
                    "VP8 " -> if (width == 0 && size >= 10) {
                        width = le(data, body + 6, 2) and 0x3fff
                        height = le(data, body + 8, 2) and 0x3fff
                    }
                    "VP8L" -> if (width == 0 && size >= 5) {
                        val bits = le(data, body + 1, 4)
                        width = (bits and 0x3fff) + 1
                        height = ((bits ushr 14) and 0x3fff) + 1
                    }
                    "ANMF" -> if (size >= 16) frames.add(le(data, body + 12, 3))
                }
                pos = body + size + (size and 1)
            }
            return if (width > 0 && height > 0) WebpInfo(width, height, frames) else null
        }

        private fun tag(data: ByteArray, at: Int) = String(data, at, 4, Charsets.US_ASCII)

        private fun le(data: ByteArray, at: Int, bytes: Int): Int {
            var value = 0
            for (i in 0 until bytes) value = value or ((data[at + i].toInt() and 0xff) shl (8 * i))
            return value
        }
    }
}
