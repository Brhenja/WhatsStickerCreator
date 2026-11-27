package dev.stickercreator

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import dev.stickercreator.projects.FileTooLargeException
import dev.stickercreator.projects.StickerType

class MainActivity : Activity() {
    private val createButtons by lazy {
        listOf<View>(
            findViewById(R.id.create_static),
            findViewById(R.id.create_animated),
            findViewById(R.id.create_audio),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        // El orden de createButtons coincide con el de StickerType.
        createButtons.zip(StickerType.values()).forEach { (button, type) ->
            button.setOnClickListener { pickFile(type) }
        }
        findViewById<View>(R.id.projects).setOnClickListener {
            startActivity(Intent(this, ProjectsActivity::class.java))
        }
        findViewById<View>(R.id.packs).setOnClickListener {
            startActivity(Intent(this, PacksActivity::class.java))
        }
        findViewById<View>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        if (!importing) {
            val store = applicationContext.projectStore()
            io.execute { store.purgeIncomplete() }
        }
    }

    override fun onResume() {
        super.onResume()
        showBusy(importing)
    }

    private fun mimeTypes(type: StickerType) = when (type) {
        StickerType.STATIC -> arrayOf("image/png", "image/jpeg", "image/webp")
        StickerType.ANIMATED, StickerType.AUDIO -> arrayOf("image/gif", "video/*")
    }

    /** Selector del sistema: no requiere permisos de almacenamiento. */
    private fun pickFile(type: StickerType) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes(type))
        try {
            startActivityForResult(intent, type.ordinal)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.error_no_picker)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val type = StickerType.values().getOrNull(requestCode) ?: return
        val uri = data?.data ?: return
        if (resultCode == RESULT_OK && !importing) importFile(type, uri)
    }

    private fun importFile(type: StickerType, uri: Uri) {
        importing = true
        showBusy(true)
        val app = applicationContext
        io.execute {
            var id: String? = null
            var error = R.string.error_import
            try {
                val resolver = app.contentResolver
                val mime = resolver.getType(uri).orEmpty()
                val accepted = mimeTypes(type).any {
                    if (it.endsWith("/*")) mime.startsWith(it.dropLast(1)) else mime == it
                }
                if (!accepted) {
                    error = R.string.error_format
                } else {
                    val name = resolver
                        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                        ?: app.getString(R.string.unnamed)
                    resolver.openInputStream(uri)?.use {
                        id = app.projectStore().create(type, name, mime, it).id
                    }
                }
            } catch (e: FileTooLargeException) {
                error = R.string.error_too_large
            } catch (e: Exception) {
                error = R.string.error_import
            }
            runOnUiThread {
                importing = false
                if (isDestroyed) return@runOnUiThread
                showBusy(false)
                val created = id
                if (created == null) toast(error) else startActivity(ProjectActivity.intent(this, created))
            }
        }
    }

    private fun showBusy(busy: Boolean) {
        findViewById<View>(R.id.progress).visibility = if (busy) View.VISIBLE else View.INVISIBLE
        createButtons.forEach { it.isEnabled = !busy }
    }

    private companion object {
        var importing = false
    }
}
