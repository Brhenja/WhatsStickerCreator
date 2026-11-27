package dev.stickercreator.engine

/** Audio PCM de 16 bits. */
object Pcm {
    const val RATE = 48_000

    /**
     * Convierte audio mono a [RATE], aplica [volume] y devuelve exactamente [length] muestras
     * (rellena con silencio si el original es más corto).
     */
    fun fit(mono: ShortArray, inputRate: Int, length: Int, volume: Float): ShortArray {
        require(inputRate > 0 && length >= 0)
        val out = ShortArray(length)
        for (i in 0 until length) {
            val position = i.toDouble() * inputRate / RATE
            val index = position.toInt()
            if (index >= mono.size) break
            val a = mono[index].toDouble()
            val b = if (index + 1 < mono.size) mono[index + 1].toDouble() else a
            val value = (a + (b - a) * (position - index)) * volume
            out[i] = value.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return out
    }

    /** [bars] niveles de 0 a 100; el más fuerte vale 100. */
    fun waveform(pcm: ShortArray, bars: Int = 64): ByteArray {
        val levels = DoubleArray(bars)
        val perBar = maxOf(1, pcm.size / bars)
        for (bar in 0 until bars) {
            val from = bar * perBar
            val to = minOf(pcm.size, from + perBar)
            var sum = 0L
            for (i in from until to) sum += Math.abs(pcm[i].toInt())
            if (to > from) levels[bar] = sum.toDouble() / (to - from)
        }
        val peak = levels.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        return ByteArray(bars) { Math.round(levels[it] / peak * 100).toInt().toByte() }
    }
}
