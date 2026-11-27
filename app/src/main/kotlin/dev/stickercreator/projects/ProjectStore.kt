package dev.stickercreator.projects

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Properties
import java.util.UUID

enum class StickerType { STATIC, ANIMATED, AUDIO }

data class Project(
    val id: String,
    val type: StickerType,
    val name: String,
    val mime: String,
    val createdAt: Long,
    val source: File,
)

class FileTooLargeException : IOException()

/**
 * Un proyecto es una carpeta con la copia del archivo original y `project.properties`.
 * Se escribe en una carpeta temporal y se renombra al final: nunca quedan proyectos a medias.
 */
class ProjectStore(private val root: File, private val maxSourceBytes: Long = MAX_SOURCE_BYTES) {

    fun create(type: StickerType, name: String, mime: String, input: InputStream): Project {
        val id = UUID.randomUUID().toString()
        val temp = File(root, TEMP_PREFIX + id)
        if (!temp.mkdirs()) throw IOException("No se pudo crear la carpeta del proyecto")
        try {
            copyLimited(input, File(temp, SOURCE))
            val props = Properties().apply {
                setProperty("type", type.name)
                setProperty("name", name)
                setProperty("mime", mime)
                setProperty("createdAt", System.currentTimeMillis().toString())
            }
            File(temp, META).outputStream().use { props.store(it, null) }
            if (!temp.renameTo(File(root, id))) throw IOException("No se pudo guardar el proyecto")
        } finally {
            temp.deleteRecursively()
        }
        return get(id) ?: throw IOException("Proyecto ilegible")
    }

    fun get(id: String): Project? {
        if (!ID.matches(id)) return null
        val dir = File(root, id)
        val meta = File(dir, META)
        val source = File(dir, SOURCE)
        if (!meta.isFile || !source.isFile) return null
        return try {
            val props = Properties().apply { meta.inputStream().use { load(it) } }
            Project(
                id = id,
                type = StickerType.valueOf(props.getProperty("type")),
                name = props.getProperty("name"),
                mime = props.getProperty("mime"),
                createdAt = props.getProperty("createdAt").toLong(),
                source = source,
            )
        } catch (e: Exception) {
            null // metadatos dañados: el proyecto se ignora
        }
    }

    /** Más recientes primero. */
    fun list(): List<Project> =
        root.list().orEmpty().mapNotNull { get(it) }.sortedByDescending { it.createdAt }

    fun delete(id: String): Boolean = ID.matches(id) && File(root, id).deleteRecursively()

    fun deleteAll(): Boolean = root.listFiles().orEmpty().all { it.deleteRecursively() }

    /** Borra restos de importaciones interrumpidas. No llamar mientras se importa. */
    fun purgeIncomplete() {
        root.listFiles().orEmpty()
            .filter { it.name.startsWith(TEMP_PREFIX) }
            .forEach { it.deleteRecursively() }
    }

    fun usedBytes(): Long = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun copyLimited(input: InputStream, target: File) {
        target.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxSourceBytes) throw FileTooLargeException()
                output.write(buffer, 0, read)
            }
            if (total == 0L) throw IOException("Archivo vacío")
        }
    }

    companion object {
        const val MAX_SOURCE_BYTES = 200L * 1024 * 1024
        private const val SOURCE = "source"
        private const val META = "project.properties"
        private const val TEMP_PREFIX = ".tmp-"
        private val ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    }
}
