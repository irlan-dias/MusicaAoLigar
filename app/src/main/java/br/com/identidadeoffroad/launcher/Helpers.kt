package br.com.identidadeoffroad.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast

/** Um app instalado que aparece na lista. */
data class AppEntry(val label: String, val component: ComponentName, val icon: Drawable) {
    val key: String get() = component.flattenToString()
}

object Apps {
    private const val PREFS = "launcher"
    private const val PINNED = "pinned"
    const val MAX_PINNED = 3

    fun list(c: Context): List<AppEntry> {
        val pm = c.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .map { r: ResolveInfo ->
                AppEntry(
                    r.loadLabel(pm).toString(),
                    ComponentName(r.activityInfo.packageName, r.activityInfo.name),
                    r.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(c: Context, e: AppEntry) {
        try {
            c.startActivity(Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(e.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        } catch (t: Throwable) {
            Toast.makeText(c, c.getString(R.string.not_installed, e.label), Toast.LENGTH_SHORT).show()
        }
    }

    /** Abre um app pelo pacote; devolve false se não estiver instalado. */
    fun launchPackage(c: Context, pkg: String): Boolean {
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { c.startActivity(i); true } catch (t: Throwable) { false }
    }

    fun pinned(c: Context): List<String> =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PINNED, "")!!
            .split("|").filter { it.isNotBlank() }

    fun setPinned(c: Context, keys: List<String>) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(PINNED, keys.take(MAX_PINNED).joinToString("|")).apply()
    }

    fun togglePin(c: Context, key: String): Boolean {
        val cur = pinned(c).toMutableList()
        return if (cur.remove(key)) { setPinned(c, cur); false } else {
            if (cur.size >= MAX_PINNED) cur.removeAt(0)
            cur.add(key); setPinned(c, cur); true
        }
    }
}
