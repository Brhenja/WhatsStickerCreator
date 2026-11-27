package dev.stickercreator

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

/** Explorador de archivos propio: lista carpetas con la API de archivos, sin base de datos. */
class BrowserActivity : Activity() {
    private val root: File = Environment.getExternalStorageDirectory()
    private var directory = root
    private var entries: List<File> = emptyList()
    private val selected = LinkedHashSet<String>()
    private val extensions by lazy { intent.getStringArrayExtra(EXTRA_TYPES)?.toSet().orEmpty() }
    private val multiple by lazy { intent.getBooleanExtra(EXTRA_MULTIPLE, false) }
    private val thumbnails = LruCache<String, Bitmap>(60)
    private val loader = Executors.newSingleThreadExecutor()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(position: Int): Any = entries[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = convertView ?: layoutInflater.inflate(R.layout.row_file, parent, false)
            bind(row, entries[position])
            return row
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)
        if (intent.getBooleanExtra(EXTRA_START_STICKERS, false)) {
            stickerFolders().firstOrNull { it.isDirectory }?.let { directory = it }
        }
        val list = findViewById<ListView>(R.id.list)
        list.emptyView = findViewById(R.id.empty)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> entries.getOrNull(position)?.let { open(it) } }
        findViewById<View>(R.id.use).setOnClickListener { finishWith(selected.toList()) }
        findViewById<View>(R.id.grant).setOnClickListener { requestAccess() }
        shortcut(R.string.folder_home) { root }
        shortcut(R.string.folder_downloads) { File(root, Environment.DIRECTORY_DOWNLOADS) }
        shortcut(R.string.folder_camera) { File(root, Environment.DIRECTORY_DCIM) }
        shortcut(R.string.folder_pictures) { File(root, Environment.DIRECTORY_PICTURES) }
        shortcut(R.string.folder_stickers) {
            stickerFolders().firstOrNull { it.isDirectory } ?: stickerFolders().first()
        }
    }

    override fun onResume() {
        super.onResume()
        show(directory)
    }

    override fun onDestroy() {
        loader.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Navegación hacia la carpeta superior")
    override fun onBackPressed() {
        val parent = directory.parentFile
        if (directory != root && parent != null) {
            show(parent)
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun stickerFolders() = listOf(
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers",
        "WhatsApp/Media/WhatsApp Stickers",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers",
    ).map { File(root, it) }

    private fun shortcut(label: Int, target: () -> File) {
        val button = Button(this).apply {
            setText(label)
            setOnClickListener { show(target()) }
        }
        findViewById<LinearLayout>(R.id.shortcuts).addView(button)
    }

    private fun hasAccess() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName"),
                    ),
                )
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        show(directory)
    }

    private fun show(target: File) {
        directory = target
        val access = hasAccess()
        findViewById<View>(R.id.grant).visibility = if (access) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.path).text =
            target.path.removePrefix(root.path).ifEmpty { getString(R.string.folder_home) }
        loader.execute {
            val found = if (!access) emptyList() else target.listFiles().orEmpty()
                .filter { !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase() in extensions) }
                .sortedWith(
                    compareByDescending<File> { it.isDirectory }
                        .thenByDescending { if (it.isDirectory) 0L else it.lastModified() }
                        .thenBy { it.name.lowercase() },
                )
            runOnUiThread {
                if (isDestroyed || directory != target) return@runOnUiThread
                entries = found
                adapter.notifyDataSetChanged()
                updateButton()
            }
        }
    }

    private fun open(file: File) {
        when {
            file.isDirectory -> show(file)
            !multiple -> finishWith(listOf(file.path))
            else -> {
                if (!selected.remove(file.path) && selected.size < 30) selected.add(file.path)
                adapter.notifyDataSetChanged()
                updateButton()
            }
        }
    }

    private fun updateButton() {
        val use = findViewById<Button>(R.id.use)
        use.visibility = if (multiple) View.VISIBLE else View.GONE
        use.isEnabled = selected.isNotEmpty()
        use.text = getString(R.string.use_selected, selected.size)
    }

    private fun bind(row: View, file: File) {
        val icon = row.findViewById<ImageView>(R.id.icon)
        row.findViewById<TextView>(R.id.name).text = file.name
        row.findViewById<TextView>(R.id.info).text =
            if (file.isDirectory) getString(R.string.folder) else Formatter.formatShortFileSize(this, file.length())
        row.isActivated = file.path in selected
        icon.tag = file.path
        val cached = thumbnails.get(file.path)
        if (cached != null) {
            icon.setImageBitmap(cached)
            return
        }
        icon.setImageResource(if (file.isDirectory) R.drawable.ic_folder else R.drawable.ic_file)
        if (file.isDirectory || file.extension.lowercase() in AUDIO_ONLY) return
        loader.execute {
            if (icon.tag != file.path) return@execute // la fila ya muestra otro archivo
            val bitmap = thumbnail(file) ?: return@execute
            thumbnails.put(file.path, bitmap)
            runOnUiThread { if (icon.tag == file.path) icon.setImageBitmap(bitmap) }
        }
    }

    private fun thumbnail(file: File): Bitmap? = try {
        if (file.extension.lowercase() in VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.path)
                retriever.getFrameAtTime(0)?.let { frame ->
                    val scale = 128f / maxOf(frame.width, frame.height, 128)
                    Bitmap.createScaledBitmap(
                        frame, maxOf(1, (frame.width * scale).toInt()), maxOf(1, (frame.height * scale).toInt()), true,
                    )
                }
            } finally {
                retriever.release()
            }
        } else if (file.length() < 20L * 1024 * 1024) {
            Images.decode(file, 128)
        } else {
            null
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun finishWith(paths: List<String>) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_PATHS, paths.toTypedArray()))
        finish()
    }

    companion object {
        const val EXTRA_PATHS = "paths"
        private const val EXTRA_TYPES = "types"
        private const val EXTRA_MULTIPLE = "multiple"
        private const val EXTRA_START_STICKERS = "stickers"

        private val VIDEO = listOf("mp4", "mkv", "webm", "3gp", "mov")
        private val AUDIO_ONLY = listOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr")
        val IMAGES = arrayOf("png", "jpg", "jpeg", "webp")
        val ANIMATIONS = (VIDEO + "gif").toTypedArray()
        val AUDIO = (AUDIO_ONLY + VIDEO).toTypedArray()
        val STICKERS = arrayOf("webp")

        fun intent(context: Context, types: Array<String>, multiple: Boolean): Intent =
            Intent(context, BrowserActivity::class.java)
                .putExtra(EXTRA_TYPES, types)
                .putExtra(EXTRA_MULTIPLE, multiple)
                .putExtra(EXTRA_START_STICKERS, types.contentEquals(STICKERS))
    }
}
