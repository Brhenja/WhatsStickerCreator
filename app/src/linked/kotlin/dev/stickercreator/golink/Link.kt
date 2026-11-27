package dev.stickercreator.golink

import android.content.Context
import dev.stickercreator.golink.wabridge.Wabridge
import java.io.File

/** Fachada sobre el puente Go (cliente no oficial). */
object Link {
    const val AVAILABLE = true

    private fun db(context: Context) = File(context.noBackupFilesDir, "wa.db")

    fun isLinked(context: Context): Boolean = Wabridge.isLinked(db(context).path)

    fun startLink(context: Context, phone: String): String = Wabridge.startLink(db(context).path, phone)

    fun waitLink() = Wabridge.waitLink(170L)

    fun send(context: Context, webp: File, ogg: File, seconds: Int, waveform: ByteArray) =
        Wabridge.sendSoundSticker(db(context).path, webp.path, ogg.path, seconds.toLong(), waveform)

    /** Borra la sesión local aunque el servidor no responda. */
    fun logout(context: Context) {
        try {
            Wabridge.logout(db(context).path)
        } finally {
            listOf("", "-wal", "-shm", "-journal").forEach { File(db(context).path + it).delete() }
        }
    }
}
