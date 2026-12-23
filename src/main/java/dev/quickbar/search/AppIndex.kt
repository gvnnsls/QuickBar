package dev.quickbar.search

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Only called on the launcher's single worker thread. */
internal class AppIndex {
    data class Snapshot(
        val entries: Map<String,ComponentName>,
        val labels: Map<String,String>
    )
    private var last: Snapshot? = null

    fun scan(context: Context): Snapshot {
        val prefs = context.getSharedPreferences("app_labels", Context.MODE_PRIVATE)
        val locale = context.resources.configuration.locales.toLanguageTags()
        val cached = prefs.all
        val next = mutableMapOf<String,String>()
        val pm = context.packageManager
        val entries = linkedMapOf<String,ComponentName>()
        val labels = linkedMapOf<String,String>()
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        for (match in pm.queryIntentActivities(query, 0)) {
            val info = match.activityInfo ?: continue
            if (!info.exported || info.packageName == context.packageName) continue
            val component = ComponentName(info.packageName, info.name)
            val id = component.flattenToString()
            if (entries.put(id, component) != null) continue
            // A replacement APK normally gets a new install path. Re-read changed
            // resources only, so a cold launch needn't map every app's APK.
            val key = "$locale|$id|${info.applicationInfo.sourceDir.hashCode()}|${match.labelRes}|${info.labelRes}"
            val name = match.nonLocalizedLabel?.toString() ?: cached[key] as? String
                ?: runCatching { match.loadLabel(pm).toString() }.getOrNull()
            if (!name.isNullOrBlank()) next[key] = name
            labels[id] = name?.takeIf { it.isNotBlank() } ?: info.packageName
        }
        if (next != cached) {
            val edit = prefs.edit().clear()
            next.forEach { (key,value) -> edit.putString(key,value) }
            edit.apply()
        }
        last?.let { if (it.labels == labels && next == cached) return it }
        return Snapshot(entries, labels).also { last = it }
    }
}
