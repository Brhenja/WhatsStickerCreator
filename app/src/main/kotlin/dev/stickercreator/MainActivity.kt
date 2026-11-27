package dev.stickercreator

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.MimeTypeMap
import dev.stickercreator.projects.FileTooLargeException
import dev.stickercreator.projects.StickerType
import java.io.File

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
        findViewById<View>(R.id.link).setOnClickListener {
            startActivity(Intent(this, LinkActivity::class.java))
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

    private fun pickFile(type: StickerType) {
        val types = if (type == StickerType.STATIC) BrowserActivity.IMAGES else BrowserActivity.ANIMATIONS
        startActivityForResult(BrowserActivity.intent(this, types, false), type.ordinal)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val type = StickerType.values().getOrNull(requestCode) ?: return
        val path = data?.getStringArrayExtra(BrowserActivity.EXTRA_PATHS)?.firstOrNull() ?: return
        if (resultCode == RESULT_OK && !importing) importFile(type, File(path))
    }

    private fun importFile(type: StickerType, file: File) {
        importing = true
        showBusy(true)
        val app = applicationContext
        io.execute {
            var id: String? = null
            var error = R.string.error_import
            try {
                val mime = MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(file.extension.lowercase()) ?: "video/*"
                file.inputStream().use { id = app.projectStore().create(type, file.name, mime, it).id }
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
