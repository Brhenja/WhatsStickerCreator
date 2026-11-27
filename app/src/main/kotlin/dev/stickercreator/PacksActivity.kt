package dev.stickercreator

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListView
import dev.stickercreator.whatsapp.Pack

class PacksActivity : Activity() {
    private var packs: List<Pack> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_packs)
        findViewById<ListView>(R.id.list).setOnItemClickListener { _, _, position, _ ->
            packs.getOrNull(position)?.let { startActivity(PackActivity.intent(this, it.id)) }
        }
        findViewById<View>(R.id.new_pack).setOnClickListener {
            newPackDialog { startActivity(PackActivity.intent(this, it.id)) }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = applicationContext
        background({ app.packStore().list() }) { result ->
            packs = result.getOrDefault(emptyList())
            val list = findViewById<ListView>(R.id.list)
            list.emptyView = findViewById(R.id.empty)
            list.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_list_item_1,
                packs.map { "${it.name}\n${it.publisher} · ${getString(R.string.sticker_count, it.stickers.size)}" },
            )
        }
    }
}
