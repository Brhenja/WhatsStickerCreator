package dev.stickercreator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import dev.stickercreator.engine.StickerRules
import java.io.ByteArrayOutputStream
import java.io.File

object Images {
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Decodifica reduciendo hasta que el lado mayor no supere [maxSide]. */
    fun decode(file: File, maxSide: Int): Bitmap? = decode(file.readBytes(), maxSide)

    fun decode(data: ByteArray, maxSide: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > maxSide) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return BitmapFactory.decodeByteArray(data, 0, data.size, options)
    }

    /** Dibuja [source] centrado y completo dentro de [target]. */
    fun drawFitted(target: Bitmap, source: Bitmap) {
        target.eraseColor(Color.TRANSPARENT)
        val scale = minOf(target.width.toFloat() / source.width, target.height.toFloat() / source.height)
        val w = source.width * scale
        val h = source.height * scale
        val left = (target.width - w) / 2
        val top = (target.height - h) / 2
        Canvas(target).drawBitmap(source, null, RectF(left, top, left + w, top + h), smooth)
    }

    fun webp(bitmap: Bitmap, quality: Int): ByteArray {
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        check(bitmap.compress(format, quality, out))
        return out.toByteArray()
    }

    /** La mejor calidad probada que entra en el límite de un sticker estático. */
    fun staticSticker(bitmap: Bitmap): ByteArray {
        for (quality in intArrayOf(95, 85, 75, 60, 45, 30, 15, 5)) {
            val data = webp(bitmap, quality)
            if (data.size <= StickerRules.MAX_STATIC_BYTES) return data
        }
        throw IllegalStateException("La imagen no entra en 100 KB")
    }

    fun trayIcon(sticker: ByteArray): ByteArray {
        val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val source = decode(sticker, StickerRules.SIDE)
        // Android 8 puede no decodificar WebP animado: se usa un icono liso.
        if (source != null) drawFitted(icon, source) else icon.eraseColor(Color.rgb(27, 127, 91))
        val out = ByteArrayOutputStream()
        check(icon.compress(Bitmap.CompressFormat.PNG, 100, out))
        return out.toByteArray()
    }
}
