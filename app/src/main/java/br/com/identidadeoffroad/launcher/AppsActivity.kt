package br.com.identidadeoffroad.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

class AppsActivity : Activity() {

    private var all: List<AppEntry> = emptyList()
    private var shown: List<AppEntry> = emptyList()
    private lateinit var adapter: BaseAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_apps)
        VolumeBar.bind(this)
        findViewById<View>(R.id.back).setOnClickListener { finish() }

        adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(p: Int) = shown[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
                val v = convert ?: layoutInflater.inflate(R.layout.app_tile, parent, false)
                val e = shown[p]
                v.findViewById<ImageView>(R.id.icon).setImageDrawable(e.icon)
                v.findViewById<TextView>(R.id.label).text = e.label
                return v
            }
        }
        val grid = findViewById<GridView>(R.id.grid)
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, p, _ -> Apps.launch(this, shown[p]) }
        grid.setOnItemLongClickListener { _, _, p, _ -> showMenu(shown[p]); true }

        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })
    }

    override fun onResume() {
        super.onResume()
        all = Apps.list(this)
        filter(findViewById<EditText>(R.id.search).text.toString())
    }

    private fun filter(q: String) {
        val t = q.trim().lowercase()
        shown = if (t.isEmpty()) all else all.filter { it.label.lowercase().contains(t) }
        adapter.notifyDataSetChanged()
    }

    private fun showMenu(e: AppEntry) {
        val isPinned = Apps.pinned(this).contains(e.key)
        val pinLabel = getString(if (isPinned) R.string.unpin else R.string.pin)
        AlertDialog.Builder(this)
            .setTitle(e.label)
            .setItems(arrayOf(pinLabel, getString(R.string.app_info))) { _, which ->
                when (which) {
                    0 -> {
                        val now = Apps.togglePin(this, e.key)
                        Toast.makeText(this, if (now) "${e.label} fixado no dock" else "${e.label} saiu do dock",
                            Toast.LENGTH_SHORT).show()
                    }
                    1 -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + e.component.packageName)))
                }
            }
            .show()
    }
}
