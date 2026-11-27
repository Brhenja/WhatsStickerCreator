package dev.stickercreator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.os.Build
import dev.stickercreator.engine.AnimationEncoder
import dev.stickercreator.projects.Project
import java.io.Closeable
import java.io.IOException

/** Entrega cuadros de 512x512 de un video o GIF. El Bitmap devuelto se reutiliza. */
interface FrameSource : Closeable {
    val durationMs: Int
    fun frame(timeMs: Int): Bitmap

    companion object {
        fun open(project: Project): FrameSource =
            if (project.mime == "image/gif") GifSource(project) else VideoSource(project.source.path)
    }
}

private fun canvasBitmap() = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)

private class VideoSource(path: String) : FrameSource {
    private val retriever = MediaMetadataRetriever()
    private val output = canvasBitmap()
    override val durationMs: Int

    init {
        try {
            retriever.setDataSource(path)
            durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()
                ?: throw IOException("Video sin duración")
        } catch (e: Exception) {
            retriever.release()
            throw e
        }
    }

    override fun frame(timeMs: Int): Bitmap {
        val micros = timeMs * 1000L
        val option = MediaMetadataRetriever.OPTION_CLOSEST
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(micros, option, 512, 512)
        } else {
            retriever.getFrameAtTime(micros, option)
        }
        val frame = decoded ?: throw IOException("No se pudo leer el cuadro")
        Images.drawFitted(output, frame)
        frame.recycle()
        return output
    }

    override fun close() = retriever.release()
}

/** Movie está obsoleto, pero es la única API del sistema que permite elegir el instante en Android 8. */
@Suppress("DEPRECATION")
private class GifSource(project: Project) : FrameSource {
    private val movie: Movie
    private val output = canvasBitmap()

    init {
        if (project.source.length() > 20L * 1024 * 1024) throw IOException("GIF demasiado grande")
        val data = project.source.readBytes()
        movie = Movie.decodeByteArray(data, 0, data.size) ?: throw IOException("GIF ilegible")
        if (movie.duration() <= 0 || movie.width() <= 0) throw IOException("GIF sin animación")
    }

    override val durationMs: Int get() = movie.duration()

    override fun frame(timeMs: Int): Bitmap {
        output.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(output)
        val scale = minOf(512f / movie.width(), 512f / movie.height())
        canvas.translate((512 - movie.width() * scale) / 2, (512 - movie.height() * scale) / 2)
        canvas.scale(scale, scale)
        movie.setTime(timeMs.coerceIn(0, movie.duration() - 1))
        movie.draw(canvas, 0f, 0f)
        return output
    }

    override fun close() = Unit
}

/** Codifica el fragmento [fromMs, fromMs + outputMs * factor) como sticker animado. */
fun encodeAnimation(
    project: Project,
    fromMs: Int,
    outputMs: Int,
    factor: Float,
    cancelled: () -> Boolean,
    progress: (Int) -> Unit,
): ByteArray = FrameSource.open(project).use { source ->
    val result = AnimationEncoder.encode(outputMs, onProgress = progress) { time, quality ->
        check(!cancelled()) { "Cancelado" }
        val sourceTime = fromMs + (time * factor).toInt()
        Images.webp(source.frame(sourceTime.coerceAtMost(source.durationMs - 1)), quality)
    } ?: throw IllegalStateException("No entra en 500 KB")
    result.webp
}
