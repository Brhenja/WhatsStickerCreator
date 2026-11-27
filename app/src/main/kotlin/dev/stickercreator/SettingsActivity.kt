package dev.stickercreator

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.widget.TextView

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        findViewById<TextView>(R.id.version).text = getString(R.string.version, version)
        findViewById<View>(R.id.delete_all).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.confirm_delete_all)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ -> refresh(deleteFirst = true) }
                .show()
        }
        refresh()
    }

    private fun refresh(deleteFirst: Boolean = false) {
        val store = applicationContext.projectStore()
        io.execute {
            if (deleteFirst) store.deleteAll()
            val used = store.usedBytes()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                findViewById<TextView>(R.id.storage).text =
                    getString(R.string.storage_used, Formatter.formatShortFileSize(this, used))
            }
        }
    }
}
