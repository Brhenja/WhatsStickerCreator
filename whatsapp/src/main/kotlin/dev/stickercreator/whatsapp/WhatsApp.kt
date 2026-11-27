package dev.stickercreator.whatsapp

import android.content.Context
import android.content.Intent

object WhatsApp {
    /** Intent oficial para que WhatsApp pida confirmación y agregue el paquete. */
    fun addPackIntent(context: Context, pack: Pack): Intent {
        val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
            .putExtra("sticker_pack_id", pack.id)
            .putExtra("sticker_pack_authority", StickerProvider.authority(context.packageName))
            .putExtra("sticker_pack_name", pack.name)
        return Intent.createChooser(intent, pack.name)
    }
}
