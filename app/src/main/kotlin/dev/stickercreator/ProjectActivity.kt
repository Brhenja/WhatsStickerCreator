package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import dev.stickercreator.projects.Project
import dev.stickercreator.projects.StickerType
import java.io.File

class ProjectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_project)
        val id = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val app = applicationContext
        val delete = findViewById<View>(R.id.delete)
        delete.setOnClickListener { confirmDelete(id) }
        io.execute {
            val project = app.projectStore().get(id)
            val preview = project?.let { loadPreview(it) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (project == null) finish() else show(project, preview)
            }
        }
    }

    private fun show(project: Project, preview: Bitmap?) {
        findViewById<TextView>(R.id.title).text = project.name
        findViewById<TextView>(R.id.details).text = getString(
            R.string.project_details,
            getString(project.type.label),
            Formatter.formatShortFileSize(this, project.source.length()),
        )
        setUpEditor(project)
        val image = findViewById<ImageView>(R.id.preview)
        if (preview == null) {
            findViewById<TextView>(R.id.no_preview).visibility = View.VISIBLE
        } else {
            image.setImageBitmap(preview)
        }
    }

    private fun setUpEditor(project: Project) {
        val target = when (project.type) {
            StickerType.STATIC -> StaticEditorActivity::class.java
            StickerType.ANIMATED -> AnimatedEditorActivity::class.java
            StickerType.AUDIO -> AudioEditorActivity::class.java
        }
        val edit = findViewById<View>(R.id.edit)
        edit.visibility = View.VISIBLE
        edit.setOnClickListener {
            startActivity(Intent(this, target).putExtra(EXTRA_PROJECT_ID, project.id))
        }
        val exported = File(project.source.parentFile, STICKER_FILE)
        val last = findViewById<View>(R.id.last_sticker)
        // El archivo puede aparecer después, al volver del editor.
        last.visibility = View.VISIBLE
        last.setOnClickListener {
            if (project.type == StickerType.AUDIO) {
                showSoundResult(this, project.source.parentFile!!)
            } else if (exported.isFile) {
                showResult(this, exported.readBytes())
            } else {
                toast(R.string.not_exported)
            }
        }
    }

    /** Vista previa reducida (un solo cuadro) para no cargar el archivo completo. */
    private fun loadPreview(project: Project): Bitmap? = try {
        val path = project.source.path
        if (project.mime.startsWith("video/")) videoFrame(path) else image(path)
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun image(path: String): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > PREVIEW_SIDE) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        return BitmapFactory.decodeFile(path, options)
    }

    private fun videoFrame(path: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                return retriever.getScaledFrameAtTime(
                    0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, PREVIEW_SIDE, PREVIEW_SIDE,
                )
            }
            val frame = retriever.getFrameAtTime(0) ?: return null
            val scale = PREVIEW_SIDE.toFloat() / maxOf(frame.width, frame.height)
            if (scale >= 1f) return frame
            return Bitmap.createScaledBitmap(
                frame,
                maxOf(1, (frame.width * scale).toInt()),
                maxOf(1, (frame.height * scale).toInt()),
                true,
            )
        } finally {
            retriever.release()
        }
    }

    private fun confirmDelete(id: String) {
        AlertDialog.Builder(this)
            .setMessage(R.string.confirm_delete)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val store = applicationContext.projectStore()
                io.execute {
                    store.delete(id)
                    runOnUiThread { finish() }
                }
            }
            .show()
    }

    companion object {
        private const val PREVIEW_SIDE = 512

        fun intent(context: Context, id: String): Intent =
            Intent(context, ProjectActivity::class.java).putExtra(EXTRA_PROJECT_ID, id)
    }
}
