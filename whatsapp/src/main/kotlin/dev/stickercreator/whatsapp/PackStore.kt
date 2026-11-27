package dev.stickercreator.whatsapp

import dev.stickercreator.engine.StickerRules
import dev.stickercreator.engine.WebpInfo
import java.io.File
import java.io.IOException
import java.util.Properties
import java.util.UUID

data class Pack(
    val id: String,
    val name: String,
    val publisher: String,
    /** null mientras el paquete está vacío. */
    val animated: Boolean?,
    val version: Int,
    val stickers: List<File>,
    val tray: File,
    /** Emojis por nombre de archivo, separados por comas. */
    val emojis: Map<String, String> = emptyMap(),
) {
    val ready: Boolean get() = stickers.size >= PackStore.MIN_STICKERS && tray.isFile
}

enum class AddResult { ADDED, INVALID, WRONG_TYPE, FULL }

class PackStore(private val root: File) {

    fun create(name: String, publisher: String): Pack {
        require(name.isNotBlank() && publisher.isNotBlank())
        if (list().size >= MAX_PACKS) throw IllegalStateException("Máximo $MAX_PACKS paquetes")
        val id = "p" + UUID.randomUUID().toString().replace("-", "")
        if (!File(root, id).mkdirs()) throw IOException("No se pudo crear el paquete")
        save(id, name.trim().take(MAX_TEXT), publisher.trim().take(MAX_TEXT), 1, emptyList())
        return get(id)!!
    }

    fun get(id: String): Pack? {
        if (!ID.matches(id)) return null
        val dir = File(root, id)
        val meta = File(dir, META)
        if (!meta.isFile) return null
        return try {
            val props = Properties().apply { meta.inputStream().use { load(it) } }
            val stickers = props.getProperty("stickers").split(',')
                .filter { STICKER.matches(it) }.map { File(dir, it) }.filter { it.isFile }
            Pack(
                id = id,
                name = props.getProperty("name"),
                publisher = props.getProperty("publisher"),
                animated = stickers.firstOrNull()?.let { WebpInfo.parse(it.readBytes())?.animated },
                version = props.getProperty("version").toInt(),
                stickers = stickers,
                tray = File(dir, TRAY),
                emojis = stickers.mapNotNull { file ->
                    props.getProperty("emoji." + file.name)?.let { file.name to it }
                }.toMap(),
            )
        } catch (e: Exception) {
            null
        }
    }

    fun list(): List<Pack> = root.list().orEmpty().mapNotNull { get(it) }.sortedBy { it.name.lowercase() }

    fun add(id: String, webp: ByteArray): AddResult {
        val pack = get(id) ?: throw IOException("El paquete no existe")
        if (StickerRules.check(webp).isNotEmpty()) return AddResult.INVALID
        val info = WebpInfo.parse(webp)!!
        if (info.animated && info.frameDurationsMs.size < 2) return AddResult.INVALID
        if (pack.animated != null && pack.animated != info.animated) return AddResult.WRONG_TYPE
        if (pack.stickers.size >= MAX_STICKERS) return AddResult.FULL
        val file = "s" + UUID.randomUUID().toString().replace("-", "") + ".webp"
        writeAtomic(File(File(root, id), file), webp)
        save(id, pack.name, pack.publisher, pack.version + 1, pack.stickers.map { it.name } + file, pack.emojis)
        return AddResult.ADDED
    }

    fun removeSticker(id: String, fileName: String) {
        val pack = get(id) ?: return
        val kept = pack.stickers.map { it.name }.filter { it != fileName }
        if (kept.size == pack.stickers.size) return
        // El icono se vuelve a generar a partir del primer sticker restante.
        if (pack.stickers.first().name == fileName) pack.tray.delete()
        save(id, pack.name, pack.publisher, pack.version + 1, kept, pack.emojis - fileName)
        File(File(root, id), fileName).delete()
    }

    /** Hasta tres emojis separados por espacios o comas; vacío vuelve al predeterminado. */
    fun setEmojis(id: String, fileName: String, text: String) {
        val pack = get(id) ?: return
        val names = pack.stickers.map { it.name }
        if (fileName !in names) return
        val value = text.split(' ', ',').filter { it.isNotBlank() && it.length <= 16 }.take(3).joinToString(",")
        val emojis = if (value.isEmpty()) pack.emojis - fileName else pack.emojis + (fileName to value)
        save(id, pack.name, pack.publisher, pack.version + 1, names, emojis)
    }

    fun setTray(id: String, png: ByteArray) {
        require(png.size <= MAX_TRAY_BYTES)
        val pack = get(id) ?: return
        writeAtomic(pack.tray, png)
    }

    fun delete(id: String): Boolean = ID.matches(id) && File(root, id).deleteRecursively()

    private fun save(
        id: String,
        name: String,
        publisher: String,
        version: Int,
        stickers: List<String>,
        emojis: Map<String, String> = emptyMap(),
    ) {
        val props = Properties()
        props.setProperty("name", name)
        props.setProperty("publisher", publisher)
        props.setProperty("version", version.toString())
        props.setProperty("stickers", stickers.joinToString(","))
        emojis.forEach { (file, value) -> props.setProperty("emoji.$file", value) }
        val bytes = java.io.ByteArrayOutputStream().also { props.store(it, null) }.toByteArray()
        writeAtomic(File(File(root, id), META), bytes)
    }

    private fun writeAtomic(target: File, data: ByteArray) {
        val temp = File(target.path + ".tmp")
        temp.writeBytes(data)
        if (!temp.renameTo(target)) {
            temp.delete()
            throw IOException("No se pudo guardar ${target.name}")
        }
    }

    companion object {
        const val MIN_STICKERS = 3
        const val MAX_STICKERS = 30
        const val MAX_PACKS = 10
        const val TRAY = "tray.png"
        const val MAX_TRAY_BYTES = 50 * 1024
        private const val MAX_TEXT = 128
        private const val META = "pack.properties"
        private val ID = Regex("p[0-9a-f]{32}")
        private val STICKER = Regex("s[0-9a-f]{32}\\.webp")

        fun directory(filesDir: File) = File(filesDir, "packs")
    }
}
