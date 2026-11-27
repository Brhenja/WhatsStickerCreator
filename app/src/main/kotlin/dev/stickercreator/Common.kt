package dev.stickercreator

import android.app.Activity
import android.content.Context
import android.widget.Toast
import dev.stickercreator.projects.ProjectStore
import dev.stickercreator.projects.StickerType
import dev.stickercreator.whatsapp.PackStore
import java.io.File
import java.util.concurrent.Executors

/** Un único hilo para disco y multimedia: un trabajo a la vez y sin servicios permanentes. */
val io = Executors.newSingleThreadExecutor()

fun Context.projectStore() = ProjectStore(File(filesDir, "projects"))

fun Context.packStore() = PackStore(PackStore.directory(filesDir))

fun Activity.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

fun Activity.toast(message: Int) = toast(getString(message))

/** Ejecuta [work] fuera del hilo de interfaz y entrega el resultado si la pantalla sigue viva. */
fun <T> Activity.background(work: () -> T, done: (Result<T>) -> Unit) {
    io.execute {
        val result = try {
            Result.success(work())
        } catch (e: Exception) {
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            Result.failure(e)
        }
        runOnUiThread { if (!isDestroyed) done(result) }
    }
}

val StickerType.label: Int
    get() = when (this) {
        StickerType.STATIC -> R.string.type_static
        StickerType.ANIMATED -> R.string.type_animated
        StickerType.AUDIO -> R.string.type_audio
    }
