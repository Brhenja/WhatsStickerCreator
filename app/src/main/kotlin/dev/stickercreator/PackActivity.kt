package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import dev.stickercreator.engine.StickerRules
import dev.stickercreator.engine.WebpInfo
import dev.stickercreator.whatsapp.AddResult
import dev.stickercreator.whatsapp.Pack
import dev.stickercreator.whatsapp.PackStore
import dev.stickercreator.whatsapp.WhatsApp
import java.io.ByteArrayOutputStream
import java.io.File

class PackActivity : Activity() {
    private val packId by lazy { intent.getStringExtra(EXTRA_ID).orEmpty() }
    private var pack: Pack? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pack)
        findViewById<View>(R.id.import_stickers).setOnClickListener { pickStickers() }
        findViewById<View>(R.id.add_whatsapp).setOnClickListener { addToWhatsApp() }
        findViewById<View>(R.id.delete).setOnClickListener { confirmDelete() }
        findViewById<GridView>(R.id.grid).setOnItemClickListener { _, _, position, _ ->
            pack?.stickers?.getOrNull(position)?.let { confirmRemove(it) }
        }
        load()
    }

    private fun load() {
        val app = applicationContext
        val id = packId
        background({
            app.ensureTray(id)
            val loaded = app.packStore().get(id)!!
            loaded to loaded.stickers.map { Images.decode(it, THUMBNAIL) }
        }) { result ->
            result.onSuccess { (loaded, thumbnails) -> show(loaded, thumbnails) }.onFailure { finish() }
        }
    }

    private fun show(loaded: Pack, thumbnails: List<Bitmap?>) {
        pack = loaded
        findViewById<TextView>(R.id.title).text = loaded.name
        findViewById<TextView>(R.id.details).text = getString(
            R.string.pack_details, loaded.stickers.size, PackStore.MAX_STICKERS, PackStore.MIN_STICKERS,
        )
        findViewById<View>(R.id.add_whatsapp).isEnabled = loaded.ready && !busy
        findViewById<View>(R.id.import_stickers).isEnabled = !busy
        val size = (96 * resources.displayMetrics.density).toInt()
        findViewById<GridView>(R.id.grid).adapter = object : BaseAdapter() {
            override fun getCount() = thumbnails.size
            override fun getItem(position: Int): Any = loaded.stickers[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val view = convertView as? ImageView ?: ImageView(this@PackActivity).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size)
                    contentDescription = getString(R.string.sticker)
                }
                val bitmap = thumbnails[position]
                if (bitmap != null) {
                    view.setImageBitmap(bitmap)
                } else {
                    view.setImageResource(R.drawable.ic_launcher)
                }
                return view
            }
        }
    }

    private fun pickStickers() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/webp")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            // Sugerencia: abrir en la carpeta de stickers de WhatsApp (el selector puede ignorarla).
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(WHATSAPP_STICKERS))
        try {
            startActivityForResult(intent, PICK)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.error_no_picker)
        }
    }

    private fun addToWhatsApp() {
        val current = pack ?: return
        try {
            startActivityForResult(WhatsApp.addPackIntent(this, current), ADD)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.error_no_whatsapp)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ADD) {
            val error = data?.getStringExtra("validation_error")
            if (error != null) {
                AlertDialog.Builder(this).setMessage(error).setPositiveButton(android.R.string.ok, null).show()
            }
        } else if (requestCode == PICK && resultCode == RESULT_OK && data != null) {
            val clip = data.clipData
            val uris = if (clip != null) {
                (0 until clip.itemCount).map { clip.getItemAt(it).uri }
            } else {
                listOfNotNull(data.data)
            }
            importStickers(uris)
        }
    }

    private fun importStickers(uris: List<Uri>) {
        busy = true
        findViewById<View>(R.id.import_stickers).isEnabled = false
        findViewById<View>(R.id.add_whatsapp).isEnabled = false
        val app = applicationContext
        val id = packId
        background({
            var added = 0
            for (uri in uris) {
                try {
                    val data = read(app, uri) ?: continue
                    val ready = normalize(data) ?: continue
                    val result = app.addToPack(id, ready)
                    if (result == AddResult.ADDED) added++
                    if (result == AddResult.FULL) break
                } catch (e: Exception) {
                    // Un archivo dañado no interrumpe el resto.
                }
            }
            added
        }) { result ->
            busy = false
            toast(getString(R.string.import_summary, result.getOrDefault(0), uris.size))
            load()
        }
    }

    private fun read(context: Context, uri: Uri): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                if (out.size() > MAX_IMPORT) return null
            }
            out.toByteArray()
        }

    /** Los válidos se copian sin tocar; los estáticos fuera de norma se vuelven a codificar. */
    private fun normalize(data: ByteArray): ByteArray? {
        val info = WebpInfo.parse(data) ?: return null
        if (StickerRules.check(data).isEmpty()) return data
        if (info.animated) return null
        val source = Images.decode(data, 1024) ?: return null
        val canvas = Bitmap.createBitmap(StickerRules.SIDE, StickerRules.SIDE, Bitmap.Config.ARGB_8888)
        Images.drawFitted(canvas, source)
        return Images.staticSticker(canvas)
    }

    private fun confirmRemove(sticker: File) {
        if (busy) return
        AlertDialog.Builder(this)
            .setMessage(R.string.confirm_remove_sticker)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val app = applicationContext
                val id = packId
                background({ app.packStore().removeSticker(id, sticker.name) }) { load() }
            }
            .show()
    }

    private fun confirmDelete() {
        if (busy) return
        AlertDialog.Builder(this)
            .setMessage(R.string.confirm_delete_pack)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val app = applicationContext
                val id = packId
                background({ app.packStore().delete(id) }) { finish() }
            }
            .show()
    }

    companion object {
        private const val EXTRA_ID = "pack_id"
        private const val PICK = 1
        private const val ADD = 2
        private const val THUMBNAIL = 192
        private const val MAX_IMPORT = 4 * 1024 * 1024
        private const val WHATSAPP_STICKERS =
            "content://com.android.externalstorage.documents/document/" +
                "primary%3AAndroid%2Fmedia%2Fcom.whatsapp%2FWhatsApp%2FMedia%2FWhatsApp%20Stickers"

        fun intent(context: Context, id: String): Intent =
            Intent(context, PackActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
