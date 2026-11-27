package dev.stickercreator.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException

/** Contrato de github.com/WhatsApp/stickers: WhatsApp lee los paquetes desde aquí. */
class StickerProvider : ContentProvider() {
    private val matcher by lazy {
        val authority = authority(context!!.packageName)
        UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "metadata", ALL_PACKS)
            addURI(authority, "metadata/*", ONE_PACK)
            addURI(authority, "stickers/*", STICKERS)
            addURI(authority, "stickers_asset/*/*", ASSET)
        }
    }

    private fun store() = PackStore(PackStore.directory(context!!.filesDir))

    override fun onCreate() = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor = when (matcher.match(uri)) {
        ALL_PACKS -> metadata(store().list().filter { it.ready })
        ONE_PACK -> metadata(listOfNotNull(store().get(uri.lastPathSegment.orEmpty())?.takeIf { it.ready }))
        STICKERS -> MatrixCursor(
            arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"),
        ).apply {
            store().get(uri.lastPathSegment.orEmpty())?.let { pack ->
                pack.stickers.forEach { addRow(arrayOf(it.name, pack.emojis[it.name] ?: "🙂", "")) }
            }
        }
        else -> throw IllegalArgumentException("URI desconocida: $uri")
    }

    private fun metadata(packs: List<Pack>): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher",
                "sticker_pack_icon", "android_play_store_link", "ios_app_download_link",
                "sticker_pack_publisher_email", "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website",
                "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack",
            ),
        )
        for (p in packs) {
            cursor.addRow(
                arrayOf<Any>(
                    p.id, p.name, p.publisher, PackStore.TRAY, "", "", "", "", "", "",
                    p.version.toString(), 0, if (p.animated == true) 1 else 0,
                ),
            )
        }
        return cursor
    }

    /** Solo entrega archivos que figuran en un paquete: no se puede leer nada más. */
    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        if (mode != "r" || matcher.match(uri) != ASSET) throw FileNotFoundException(uri.toString())
        val pack = store().get(uri.pathSegments[1]) ?: throw FileNotFoundException(uri.toString())
        val name = uri.pathSegments[2]
        val file = if (name == PackStore.TRAY) pack.tray else pack.stickers.find { it.name == name }
        if (file == null || !file.isFile) throw FileNotFoundException(uri.toString())
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(descriptor, 0, file.length())
    }

    override fun getType(uri: Uri): String? {
        val authority = authority(context!!.packageName)
        return when (matcher.match(uri)) {
            ALL_PACKS -> "vnd.android.cursor.dir/vnd.$authority.metadata"
            ONE_PACK -> "vnd.android.cursor.item/vnd.$authority.metadata"
            STICKERS -> "vnd.android.cursor.dir/vnd.$authority.stickers"
            ASSET -> if (uri.lastPathSegment == PackStore.TRAY) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException()

    companion object {
        private const val ALL_PACKS = 1
        private const val ONE_PACK = 2
        private const val STICKERS = 3
        private const val ASSET = 4

        fun authority(packageName: String) = "$packageName.stickercontentprovider"
    }
}
