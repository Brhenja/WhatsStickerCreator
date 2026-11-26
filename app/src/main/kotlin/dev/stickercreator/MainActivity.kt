package dev.stickercreator

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (24 * resources.displayMetrics.density).toInt()
        setContentView(TextView(this).apply {
            setText(R.string.stage_notice)
            gravity = Gravity.CENTER
            textSize = 18f
            setPadding(padding, padding, padding, padding)
        })
    }
}
