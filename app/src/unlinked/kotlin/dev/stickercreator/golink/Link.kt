package dev.stickercreator.golink

import android.content.Context
import java.io.File

/** Compilación sin el puente Go: el envío no está disponible. */
object Link {
    const val AVAILABLE = false

    private fun unavailable(): Nothing = throw UnsupportedOperationException("Compilación sin módulo de envío")

    fun isLinked(context: Context): Boolean = false
    fun startLink(context: Context, phone: String): String = unavailable()
    fun waitLink(): Unit = unavailable()
    fun send(context: Context, webp: File, ogg: File, seconds: Int, waveform: ByteArray): Unit = unavailable()
    fun logout(context: Context): Unit = unavailable()
}
