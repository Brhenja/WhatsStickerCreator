package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.widget.EditText
import android.widget.LinearLayout
import dev.stickercreator.whatsapp.AddResult
import dev.stickercreator.whatsapp.Pack

/** Agrega el sticker y genera el icono del paquete si falta. Llamar fuera del hilo de interfaz. */
fun Context.addToPack(packId: String, sticker: ByteArray): AddResult {
    val store = packStore()
    val result = store.add(packId, sticker)
    ensureTray(packId)
    return result
}

fun Context.ensureTray(packId: String) {
    val store = packStore()
    val pack = store.get(packId) ?: return
    val first = pack.stickers.firstOrNull() ?: return
    if (!pack.tray.isFile) store.setTray(packId, Images.trayIcon(first.readBytes()))
}

val AddResult.message: Int
    get() = when (this) {
        AddResult.ADDED -> R.string.added_to_pack
        AddResult.INVALID -> R.string.sticker_invalid
        AddResult.WRONG_TYPE -> R.string.sticker_wrong_type
        AddResult.FULL -> R.string.pack_full
    }

fun Activity.newPackDialog(onCreated: (Pack) -> Unit) {
    fun field(hint: Int) = EditText(this).apply {
        setHint(hint)
        setSingleLine(true)
        filters = arrayOf<InputFilter>(InputFilter.LengthFilter(128))
    }
    val name = field(R.string.pack_name)
    val author = field(R.string.pack_author)
    val form = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (20 * resources.displayMetrics.density).toInt()
        setPadding(padding, 0, padding, 0)
        addView(name)
        addView(author)
    }
    AlertDialog.Builder(this)
        .setTitle(R.string.new_pack)
        .setView(form)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(android.R.string.ok) { _, _ ->
            val packName = name.text.toString().trim()
            val publisher = author.text.toString().trim()
            if (packName.isEmpty() || publisher.isEmpty()) {
                toast(R.string.pack_fields_required)
            } else {
                val app = applicationContext
                background({ app.packStore().create(packName, publisher) }) { result ->
                    result.onSuccess(onCreated).onFailure { toast(R.string.error_pack) }
                }
            }
        }
        .show()
}

/** Pide un paquete (existente o nuevo) y le agrega el sticker. */
fun Activity.chooseAndAdd(sticker: ByteArray) {
    val app = applicationContext
    fun add(pack: Pack) = background({ app.addToPack(pack.id, sticker) }) { result ->
        result.onSuccess { toast(it.message) }.onFailure { toast(R.string.error_pack) }
    }
    background({ app.packStore().list() }) { result ->
        val packs = result.getOrDefault(emptyList())
        val names = packs.map { "${it.name} (${it.stickers.size})" } + getString(R.string.new_pack)
        AlertDialog.Builder(this)
            .setTitle(R.string.add_to_pack)
            .setItems(names.toTypedArray()) { _, which ->
                if (which < packs.size) add(packs[which]) else newPackDialog { add(it) }
            }
            .show()
    }
}
