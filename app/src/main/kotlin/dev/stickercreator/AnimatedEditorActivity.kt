package dev.stickercreator

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import dev.stickercreator.engine.AnimationEncoder
import dev.stickercreator.projects.Project
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class AnimatedEditorActivity : Activity() {
    private val speeds = floatArrayOf(0.5f, 1f, 1.5f, 2f)
    private val cancelled = AtomicBoolean(false)
    private var sourceMs = 0

    private val start by lazy { findViewById<SeekBar>(R.id.start) }
    private val length by lazy { findViewById<SeekBar>(R.id.length) }
    private val speed by lazy { findViewById<Spinner>(R.id.speed) }
    private val export by lazy { findViewById<View>(R.id.export) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_animated_editor)
        val id = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val app = applicationContext
        export.isEnabled = false
        speed.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, speeds.map { "${it}x" },
        )
        speed.setSelection(1)

        background({
            val project = app.projectStore().get(id)!!
            FrameSource.open(project).use { project to it.durationMs }
        }) { result ->
            result.onSuccess { (project, duration) -> ready(project, duration) }
                .onFailure {
                    toast(R.string.error_open)
                    finish()
                }
        }
    }

    private fun ready(project: Project, duration: Int) {
        sourceMs = duration
        // Pasos de 100 ms.
        start.max = maxOf(0, (duration - MIN_CLIP_MS) / 100)
        length.max = (minOf(duration, MAX_CLIP_MS) / 100).coerceAtLeast(MIN_CLIP_MS / 100)
        length.progress = length.max
        start.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = describe()
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = preview(project)
        })
        length.setOnSeekBarChangeListener(onSeek { describe() })
        export.isEnabled = true
        export.setOnClickListener { encode(project) }
        describe()
        preview(project)
    }

    private fun startMs() = start.progress * 100

    private fun clipMs() = minOf(maxOf(length.progress * 100, MIN_CLIP_MS), sourceMs - startMs())

    private fun describe() {
        findViewById<TextView>(R.id.range).text =
            getString(R.string.range, startMs() / 1000f, clipMs() / 1000f)
    }

    private fun preview(project: Project) {
        val time = startMs()
        background<Bitmap>({ FrameSource.open(project).use { it.frame(time) } }) { result ->
            result.onSuccess { findViewById<ImageView>(R.id.frame).setImageBitmap(it) }
        }
    }

    private fun encode(project: Project) {
        val from = startMs()
        val clip = clipMs()
        val factor = speeds[speed.selectedItemPosition]
        // El resultado no puede superar los 10 s: a velocidad lenta se acorta el fragmento.
        val output = minOf((clip / factor).toInt(), MAX_CLIP_MS)
        if (output < 200) {
            toast(R.string.clip_too_short)
            return
        }
        val bar = findViewById<ProgressBar>(R.id.progress)
        setBusy(true)
        background({
            FrameSource.open(project).use { source ->
                val result = AnimationEncoder.encode(
                    output,
                    onProgress = { percent -> runOnUiThread { bar.progress = percent } },
                ) { time, quality ->
                    check(!cancelled.get()) { "Cancelado" }
                    val sourceTime = from + (time * factor).toInt()
                    Images.webp(source.frame(sourceTime.coerceAtMost(source.durationMs - 1)), quality)
                } ?: throw IllegalStateException("No entra en 500 KB")
                File(project.source.parentFile, STICKER_FILE).writeBytes(result.webp)
                result.webp
            }
        }) { result ->
            setBusy(false)
            result.onSuccess { showResult(this, it) }.onFailure { toast(R.string.error_export_animated) }
        }
    }

    private fun setBusy(busy: Boolean) {
        export.isEnabled = !busy
        findViewById<ProgressBar>(R.id.progress).visibility = if (busy) View.VISIBLE else View.INVISIBLE
        if (busy) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onDestroy() {
        cancelled.set(true) // salir de la pantalla detiene la codificación
        super.onDestroy()
    }

    private companion object {
        const val MIN_CLIP_MS = 500
        const val MAX_CLIP_MS = 10_000
    }
}
