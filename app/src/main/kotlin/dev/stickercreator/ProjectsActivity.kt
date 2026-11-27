package dev.stickercreator

import android.app.Activity
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import dev.stickercreator.projects.Project
import java.util.Date

class ProjectsActivity : Activity() {
    private var projects: List<Project> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_projects)
        findViewById<ListView>(R.id.list).setOnItemClickListener { _, _, position, _ ->
            projects.getOrNull(position)?.let { startActivity(ProjectActivity.intent(this, it.id)) }
        }
    }

    override fun onResume() {
        super.onResume()
        val store = applicationContext.projectStore()
        io.execute {
            val loaded = store.list()
            runOnUiThread { if (!isDestroyed) show(loaded) }
        }
    }

    private fun show(loaded: List<Project>) {
        projects = loaded
        val dateFormat = DateFormat.getMediumDateFormat(this)
        val rows = loaded.map {
            "${it.name}\n${getString(it.type.label)} · ${dateFormat.format(Date(it.createdAt))}"
        }
        val list = findViewById<ListView>(R.id.list)
        list.emptyView = findViewById<TextView>(R.id.empty)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
    }
}
