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
