package dev.stickercreator.engine

/** Elige cuadros por segundo y calidad para que la animación entre en el límite. */
object AnimationEncoder {
    data class Setting(val fps: Int, val quality: Int)

    val LADDER = listOf(
        Setting(12, 75), Setting(12, 55), Setting(12, 35), Setting(10, 30),
        Setting(8, 30), Setting(8, 15), Setting(6, 12), Setting(5, 5),
    )

    class Result(val webp: ByteArray, val setting: Setting)

    /**
     * @param encodeFrame devuelve el WebP estático del instante pedido (ms desde el inicio de la salida).
     * @return null si ni el ajuste más liviano entra en [maxBytes].
     */
    fun encode(
        durationMs: Int,
        side: Int = StickerRules.SIDE,
        maxBytes: Int = StickerRules.MAX_ANIMATED_BYTES,
        onProgress: (Int) -> Unit = {},
        encodeFrame: (timeMs: Int, quality: Int) -> ByteArray,
    ): Result? {
        require(durationMs in 200..StickerRules.MAX_DURATION_MS)
        for ((index, setting) in LADDER.withIndex()) {
            val count = maxOf(2, durationMs * setting.fps / 1000)
            // Una muestra de 3 cuadros evita codificar completo un ajuste que no puede entrar.
            if (index < LADDER.lastIndex) {
                val sample = (0..2).sumOf { encodeFrame(durationMs * it / 3, setting.quality).size }
                if (sample / 3L * count > maxBytes * 11L / 10) continue
            }
            val builder = AnimatedWebpBuilder(side, side)
            for (i in 0 until count) {
                val start = durationMs * i / count
                val end = durationMs * (i + 1) / count
                builder.add(encodeFrame(start, setting.quality), end - start)
                onProgress((i + 1) * 100 / count)
                if (builder.size > maxBytes) break
            }
            if (builder.frameCount == count && builder.size <= maxBytes) {
                return Result(builder.build(), setting)
            }
        }
        return null
    }
}
