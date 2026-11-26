package dev.stickercreator.engine

/** Límites de la guía oficial de paquetes: github.com/WhatsApp/stickers (Android/README.md). */
object StickerRules {
    const val SIDE = 512
    const val MAX_STATIC_BYTES = 100 * 1024
    const val MAX_ANIMATED_BYTES = 500 * 1024
    const val MAX_DURATION_MS = 10_000
    const val MIN_FRAME_MS = 8

    enum class Problem { INVALID_WEBP, WRONG_SIZE, TOO_HEAVY, TOO_LONG, FRAME_TOO_SHORT }

    fun check(file: ByteArray): Set<Problem> {
        val info = WebpInfo.parse(file) ?: return setOf(Problem.INVALID_WEBP)
        val problems = mutableSetOf<Problem>()
        if (info.width != SIDE || info.height != SIDE) problems += Problem.WRONG_SIZE
        val maxBytes = if (info.animated) MAX_ANIMATED_BYTES else MAX_STATIC_BYTES
        if (file.size > maxBytes) problems += Problem.TOO_HEAVY
        if (info.durationMs > MAX_DURATION_MS) problems += Problem.TOO_LONG
        if (info.frameDurationsMs.any { it < MIN_FRAME_MS }) problems += Problem.FRAME_TOO_SHORT
        return problems
    }
}
