package dev.stickercreator

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import dev.stickercreator.golink.Link
import java.util.concurrent.Executors

class LinkActivity : Activity() {
    private val phone by lazy { findViewById<EditText>(R.id.phone) }
    private val accept by lazy { findViewById<CheckBox>(R.id.accept) }
    private val request by lazy { findViewById<View>(R.id.request_code) }
    private val unlink by lazy { findViewById<View>(R.id.unlink) }
    private val status by lazy { findViewById<TextView>(R.id.status) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_link)
        // El código no debe cortarse porque se apague la pantalla.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        request.setOnClickListener { requestCode() }
        unlink.setOnClickListener {
            run({ Link.logout(applicationContext) }) { refresh() }
        }
        refresh()
    }

    private fun refresh() {
        request.isEnabled = false
        unlink.isEnabled = false
        if (!Link.AVAILABLE) {
            status.setText(R.string.link_unavailable)
            return
        }
        run({ Link.isLinked(applicationContext) }) { result ->
            val linked = result.getOrDefault(false)
            status.setText(if (linked) R.string.linked else R.string.not_linked)
            request.isEnabled = !linked
            unlink.isEnabled = linked
        }
    }

    private fun requestCode() {
        val number = phone.text.filter { it.isDigit() }.toString()
        if (number.length < 8 || !accept.isChecked) {
            toast(R.string.link_requirements)
            return
        }
        request.isEnabled = false
        status.setText(R.string.requesting)
        run({ Link.startLink(applicationContext, number) }) { result ->
            result.onSuccess { code ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("code", code))
                status.text = getString(R.string.pairing_code, code)
                run({ Link.waitLink() }) { done ->
                    done.onSuccess { refresh() }.onFailure { failed(it) }
                }
            }.onFailure { failed(it) }
        }
    }

    private fun failed(error: Throwable) {
        status.text = getString(R.string.error_link, error.message.orEmpty())
        request.isEnabled = true
    }

    /** Hilo aparte: la vinculación puede esperar varios minutos. */
    private fun <T> run(work: () -> T, done: (Result<T>) -> Unit) {
        network.execute {
            val result = runCatching(work)
            runOnUiThread { if (!isDestroyed) done(result) }
        }
    }

    private companion object {
        val network = Executors.newCachedThreadPool()
    }
}
