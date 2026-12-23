package dev.quickbar.search

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal class LocalData(private val context:Context) {
    private val prefs=context.getSharedPreferences("quickbar",0)
    private val counts=context.getSharedPreferences("launch_counts",0)
    fun options()=runCatching { JSONObject(prefs.getString("options","{}") ?: "{}") }.getOrElse { JSONObject() }
    fun rank(pkg:String)=counts.getInt(pkg,0)
    fun launched(pkg:String)=counts.edit().putInt(pkg,rank(pkg)+1).apply()
    fun reset() {
        counts.edit().clear().apply()
        File(context.filesDir,"launches.cfg").delete()
    }
    fun history():List<String> {
        val list=JSONArray(prefs.getString("recent","[]") ?: "[]")
        return List(list.length()){list.getString(it)}
    }
    fun remember(text:String) {
        val entries=(listOf(text)+history()).distinct().take(20)
        prefs.edit().putString("recent",JSONArray(entries).toString()).apply()
    }
    fun removeEntry(entry:String) {
        prefs.edit().putString("recent",JSONArray(history()-entry).toString()).apply()
    }
    fun clear() {
        prefs.edit().remove("recent").apply()
        File(context.filesDir,"history.cfg").delete()
    }

    // Godot stored ConfigFile data under user:// (Android's private filesDir).
    // Read only these two known formats and never evaluate serialized expressions.
    fun importLegacy() {
        if(prefs.getBoolean("native_import",false)) return
        var failed=false
        fun read(name:String)=runCatching {
            val file=File(context.filesDir,name)
            if(file.isFile) { require(file.length()<=1048576); file.readText() } else ""
        }.getOrElse { failed=true; "" }
        val edit=counts.edit()
        for(line in read("launches.cfg").lines()) {
            val name=line.substringBefore('=').trim().trim('"')
            val n=line.substringAfter('=').trim().toIntOrNull() ?: continue
            if(n>0 && '.' in name && !counts.contains(name)) edit.putInt(name,n)
        }
        edit.apply()
        val update=prefs.edit()
        if(options().optBoolean("history") && !prefs.contains("recent")) {
            val raw=read("history.cfg").substringAfter("entries=","").trim()
            if(raw.isNotBlank()) runCatching {
                val list=JSONArray(raw)
                update.putString("recent",JSONArray(List(minOf(20,list.length())){list.getString(it)}).toString())
            }.onFailure { failed=true }
        }
        if(!failed) update.putBoolean("native_import",true)
        update.apply()
    }
}
