package dev.stickercreator

import android.content.Context
import dev.stickercreator.projects.ProjectStore
import dev.stickercreator.projects.StickerType
import java.io.File
import java.util.concurrent.Executors

/** Un único hilo para disco: un trabajo a la vez y sin servicios permanentes. */
val io = Executors.newSingleThreadExecutor()

fun Context.projectStore() = ProjectStore(File(filesDir, "projects"))

val StickerType.label: Int
    get() = when (this) {
        StickerType.STATIC -> R.string.type_static
        StickerType.ANIMATED -> R.string.type_animated
        StickerType.AUDIO -> R.string.type_audio
    }
