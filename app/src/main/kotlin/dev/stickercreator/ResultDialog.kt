package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.text.format.Formatter
import android.widget.ImageView
import android.widget.SeekBar
import java.nio.ByteBuffer
import android.content.Intent
import android.media.MediaPlayer
import dev.stickercreator.engine.WebpInfo
import dev.stickercreator.golink.Link
import java.io.File

const val EXTRA_PROJECT_ID = "project_id"
const val STICKER_FILE = "sticker.webp"

fun onSeek(changed: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
    override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = changed(progress)
    override fun onStartTrackingTouch(bar: SeekBar) = Unit
    override fun onStopTrackingTouch(bar: SeekBar) = Unit
}

/** Muestra el sticker (animado desde Android 9) y a continuación elige el paquete. */
fun showResult(activity: Activity, sticker: ByteArray) {
    val image = ImageView(activity).apply {
        adjustViewBounds = true
        minimumHeight = (240 * resources.displayMetrics.density).toInt()
        contentDescription = activity.getString(R.string.preview)
    }
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(sticker)))
            image.setImageDrawable(drawable)
            if (drawable is AnimatedImageDrawable) drawable.start()
        } else {
            image.setImageBitmap(Images.decode(sticker, 512))
        }
    } catch (e: Exception) {
        activity.toast(R.string.no_preview)
    }
    AlertDialog.Builder(activity)
        .setTitle(
            activity.getString(
                R.string.sticker_ready,
                Formatter.formatShortFileSize(activity, sticker.size.toLong()),
            ),
        )
        .setView(image)
        .setNegativeButton(R.string.close, null)
        .setPositiveButton(R.string.add_to_pack) { _, _ -> activity.chooseAndAdd(sticker) }
        .show()
}

const val AUDIO_FILE = "audio.ogg"
const val WAVEFORM_FILE = "waveform.bin"

/** Previsualiza animación y sonido en bucle, con la opción de enviarlo. */
fun showSoundResult(activity: Activity, directory: File) {
    val webp = File(directory, STICKER_FILE)
    val ogg = File(directory, AUDIO_FILE)
    val waveform = File(directory, WAVEFORM_FILE)
    if (!webp.isFile || !ogg.isFile || !waveform.isFile) {
        activity.toast(R.string.not_exported)
        return
    }
    val image = ImageView(activity).apply {
        adjustViewBounds = true
        minimumHeight = (240 * resources.displayMetrics.density).toInt()
        contentDescription = activity.getString(R.string.preview)
    }
    var player: MediaPlayer? = null
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(webp.readBytes())))
            image.setImageDrawable(drawable)
            if (drawable is AnimatedImageDrawable) drawable.start()
        }
        val created = MediaPlayer()
        player = created
        created.setDataSource(ogg.path)
        created.isLooping = true
        created.prepare()
        created.start()
    } catch (e: Exception) {
        activity.toast(R.string.no_preview)
    }
    AlertDialog.Builder(activity)
        .setTitle(R.string.sound_ready)
        .setView(image)
        .setNegativeButton(R.string.close, null)
        .setPositiveButton(R.string.send_to_me) { _, _ -> activity.sendSound(webp, ogg, waveform) }
        .setOnDismissListener { player?.release() }
        .show()
}

private fun Activity.sendSound(webp: File, ogg: File, waveform: File) {
    if (!Link.AVAILABLE) {
        toast(R.string.link_unavailable)
        return
    }
    val app = applicationContext
    toast(R.string.sending)
    background({
        if (!Link.isLinked(app)) {
            false
        } else {
            val durationMs = WebpInfo.parse(webp.readBytes())!!.durationMs
            Link.send(app, webp, ogg, maxOf(1, (durationMs + 500) / 1000), waveform.readBytes())
            true
        }
    }) { result ->
        result.onSuccess { sent ->
            if (sent) {
                toast(R.string.sent)
            } else {
                toast(R.string.link_first)
                startActivity(Intent(this, LinkActivity::class.java))
            }
        }.onFailure { toast(getString(R.string.error_send, it.message.orEmpty())) }
    }
}
