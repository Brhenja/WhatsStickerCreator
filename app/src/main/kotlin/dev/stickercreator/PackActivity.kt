package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import dev.stickercreator.engine.StickerRules
import dev.stickercreator.engine.WebpInfo
import dev.stickercreator.whatsapp.AddResult
import dev.stickercreator.whatsapp.Pack
import dev.stickercreator.whatsapp.PackStore
import dev.stickercreator.whatsapp.WhatsApp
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
            pack?.stickers?.getOrNull(position)?.let { editSticker(it) }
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
        startActivityForResult(BrowserActivity.intent(this, BrowserActivity.STICKERS, true), PICK)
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
            val paths = data.getStringArrayExtra(BrowserActivity.EXTRA_PATHS).orEmpty()
            importStickers(paths.map { File(it) })
        }
    }

    private fun importStickers(files: List<File>) {
        busy = true
        findViewById<View>(R.id.import_stickers).isEnabled = false
        findViewById<View>(R.id.add_whatsapp).isEnabled = false
        val app = applicationContext
        val id = packId
        background({
            var added = 0
            for (file in files) {
                try {
                    if (file.length() > MAX_IMPORT) continue
                    val data = file.readBytes()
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
            toast(getString(R.string.import_summary, result.getOrDefault(0), files.size))
            load()
        }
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

    private fun editSticker(sticker: File) {
        if (busy) return
        val input = EditText(this).apply {
            setHint(R.string.emoji_hint)
            setText(pack?.emojis?.get(sticker.name)?.replace(",", " ").orEmpty())
        }
        val app = applicationContext
        val id = packId
        AlertDialog.Builder(this)
            .setTitle(R.string.sticker_emojis)
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.delete) { _, _ ->
                background({ app.packStore().removeSticker(id, sticker.name) }) { load() }
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val text = input.text.toString()
                background({ app.packStore().setEmojis(id, sticker.name, text) }) { load() }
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

        fun intent(context: Context, id: String): Intent =
            Intent(context, PackActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
