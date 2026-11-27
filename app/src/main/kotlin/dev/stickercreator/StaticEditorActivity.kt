package dev.stickercreator

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.RadioGroup
import android.widget.SeekBar
import dev.stickercreator.engine.PixelOps
import java.io.File

class StaticEditorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_static_editor)
        val id = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val app = applicationContext
        val editor = findViewById<EditorView>(R.id.editor)
        val export = findViewById<View>(R.id.export)
        export.isEnabled = false

        background({
            val project = app.projectStore().get(id)!!
            project to Images.decode(project.source, 1024)!!
        }) { result ->
            result.onSuccess { (project, bitmap) ->
                editor.setImage(bitmap)
                export.isEnabled = true
                export.setOnClickListener { exportSticker(editor, project.source.parentFile!!) }
            }.onFailure {
                toast(R.string.error_open)
                finish()
            }
        }

        findViewById<RadioGroup>(R.id.modes).setOnCheckedChangeListener { _, checked ->
            editor.mode = when (checked) {
                R.id.mode_color -> EditorView.Mode.COLOR
                R.id.mode_brush -> EditorView.Mode.BRUSH
                else -> EditorView.Mode.MOVE
            }
        }
        findViewById<SeekBar>(R.id.tolerance).setOnSeekBarChangeListener(onSeek { editor.tolerance = it })
        findViewById<View>(R.id.undo).setOnClickListener { editor.undo() }
        findViewById<View>(R.id.center).setOnClickListener { editor.center() }
    }

    private fun exportSticker(editor: EditorView, directory: File) {
        val rendered: Bitmap = editor.render() ?: return
        val outline = findViewById<CheckBox>(R.id.outline).isChecked
        val button = findViewById<View>(R.id.export)
        button.isEnabled = false
        background({
            if (outline) {
                val w = rendered.width
                val h = rendered.height
                val pixels = IntArray(w * h)
                rendered.getPixels(pixels, 0, w, 0, 0, w, h)
                PixelOps.addOutline(pixels, w, h, 8)
                rendered.setPixels(pixels, 0, w, 0, 0, w, h)
            }
            Images.staticSticker(rendered).also { File(directory, STICKER_FILE).writeBytes(it) }
        }) { result ->
            button.isEnabled = true
            result.onSuccess { showResult(this, it) }.onFailure { toast(R.string.error_export) }
        }
    }
}
