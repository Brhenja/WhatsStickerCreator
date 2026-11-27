package dev.stickercreator

import android.app.Activity
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import dev.stickercreator.engine.Pcm
import dev.stickercreator.engine.WebpInfo
import dev.stickercreator.projects.Project
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class AudioEditorActivity : Activity() {
    private val cancelled = AtomicBoolean(false)
    private var project: Project? = null
    private var sourceMs = 0
    private var audioFile: File? = null

    private val start by lazy { findViewById<SeekBar>(R.id.start) }
    private val length by lazy { findViewById<SeekBar>(R.id.length) }
    private val audioStart by lazy { findViewById<SeekBar>(R.id.audio_start) }
    private val volume by lazy { findViewById<SeekBar>(R.id.volume) }
    private val export by lazy { findViewById<View>(R.id.export) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_audio_editor)
        export.isEnabled = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            toast(R.string.audio_needs_android10)
            finish()
            return
        }
        val id = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val app = applicationContext
        background({
            val loaded = app.projectStore().get(id)!!
            FrameSource.open(loaded).use { loaded to it.durationMs }
        }) { result ->
            result.onSuccess { (loaded, duration) -> ready(loaded, duration) }
                .onFailure {
                    toast(R.string.error_open)
                    finish()
                }
        }
        findViewById<View>(R.id.pick_audio).setOnClickListener {
            startActivityForResult(BrowserActivity.intent(this, BrowserActivity.AUDIO, false), PICK_AUDIO)
        }
    }

    private fun ready(loaded: Project, duration: Int) {
        project = loaded
        sourceMs = duration
        start.max = maxOf(0, (duration - 500) / 100)
        length.max = (minOf(duration, 10_000) / 100).coerceAtLeast(5)
        length.progress = length.max
        volume.progress = 100
        for (bar in listOf(length, audioStart, volume)) bar.setOnSeekBarChangeListener(onSeek { describe() })
        start.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = describe()
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = preview(loaded)
        })
        // El audio externo elegido antes queda guardado junto al proyecto.
        val saved = File(loaded.source.parentFile, EXTERNAL_AUDIO)
        useAudio(if (saved.isFile) saved else loaded.source)
        export.isEnabled = true
        export.setOnClickListener { create(loaded) }
        preview(loaded)
    }

    private fun useAudio(file: File) {
        audioFile = file
        background({ durationOf(file) }) { result ->
            audioStart.max = maxOf(0, (result.getOrDefault(0) - 500) / 100)
            audioStart.progress = 0
            describe()
        }
    }

    private fun durationOf(file: File): Int {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
        } finally {
            retriever.release()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val path = data?.getStringArrayExtra(BrowserActivity.EXTRA_PATHS)?.firstOrNull() ?: return
        if (requestCode != PICK_AUDIO || resultCode != RESULT_OK) return
        val id = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()
        val app = applicationContext
        background({
            val source = File(path)
            check(source.length() <= 100L * 1024 * 1024)
            val target = File(app.projectStore().get(id)!!.source.parentFile, EXTERNAL_AUDIO)
            source.copyTo(target, overwrite = true)
        }) { result -> result.onSuccess { useAudio(it) }.onFailure { toast(R.string.error_import) } }
    }

    private fun describe() {
        findViewById<TextView>(R.id.range).text =
            getString(R.string.range, start.progress / 10f, length.progress / 10f)
        val external = audioFile?.name == EXTERNAL_AUDIO
        findViewById<TextView>(R.id.audio_info).text = getString(
            R.string.audio_info,
            getString(if (external) R.string.audio_external else R.string.audio_from_video),
            audioStart.progress / 10f,
            volume.progress,
        )
    }

    private fun preview(loaded: Project) {
        val time = start.progress * 100
        background({ FrameSource.open(loaded).use { it.frame(time) } }) { result ->
            result.onSuccess { findViewById<ImageView>(R.id.frame).setImageBitmap(it) }
        }
    }

    private fun create(loaded: Project) {
        val from = start.progress * 100
        val clip = minOf(maxOf(length.progress * 100, 500), sourceMs - from)
        val audioFrom = audioStart.progress * 100
        val gain = volume.progress / 100f
        val audio = audioFile ?: return
        if (clip < 200) {
            toast(R.string.clip_too_short)
            return
        }
        val bar = findViewById<ProgressBar>(R.id.progress)
        setBusy(true)
        background({
            // El audio se decodifica primero: si falla, no se pierde tiempo codificando la imagen.
            // Se omiten 100 ms para compensar el retraso de reproducción de WhatsApp.
            val decoded = Audio.decode(audio, audioFrom + 100, clip)
            val webp = encodeAnimation(loaded, from, clip, 1f, cancelled::get) { percent ->
                runOnUiThread { bar.progress = percent }
            }
            val duration = WebpInfo.parse(webp)!!.durationMs
            val pcm = Pcm.fit(decoded.mono, decoded.rate, duration * (Pcm.RATE / 1000), gain)
            val directory = loaded.source.parentFile!!
            Audio.encodeOgg(pcm, File(directory, AUDIO_FILE))
            File(directory, WAVEFORM_FILE).writeBytes(Pcm.waveform(pcm))
            File(directory, STICKER_FILE).writeBytes(webp)
            directory
        }) { result ->
            setBusy(false)
            result.onSuccess { showSoundResult(this, it) }.onFailure {
                toast(getString(R.string.error_audio, it.message.orEmpty()))
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        export.isEnabled = !busy
        findViewById<View>(R.id.pick_audio).isEnabled = !busy
        findViewById<ProgressBar>(R.id.progress).visibility = if (busy) View.VISIBLE else View.INVISIBLE
        if (busy) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onDestroy() {
        cancelled.set(true)
        super.onDestroy()
    }

    private companion object {
        const val PICK_AUDIO = 1
        const val EXTERNAL_AUDIO = "external_audio"
    }
}
