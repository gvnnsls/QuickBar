package dev.quickbar.search

import android.app.Activity
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.text.InputFilter
import android.widget.EditText
import android.widget.Toast
import org.json.JSONObject
import java.time.ZoneId
import java.util.Locale

internal class Preferences(private val host: Activity, private val notify: (String) -> Unit) {
    private val store = host.getSharedPreferences("quickbar", 0)
    val data = JSONObject(store.getString("options", "{}") ?: "{}")
    private fun t(en: String, pt: String) = if (Locale.getDefault().language == "pt") pt else en
    private fun save() {
        store.edit().putString("options", data.toString()).apply()
        notify("preferences")
    }
    private fun menu(title: String, rows: List<String>, select: (Int) -> Unit) {
        AlertDialog.Builder(host).setTitle(title).setItems(rows.toTypedArray()) { _, i -> select(i) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
    private fun confirm(label: String, action: () -> Unit) {
        AlertDialog.Builder(host).setTitle(label).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(android.R.string.ok) { _, _ -> action() }.show()
    }
    private fun edit(title: String, current: String, apply: (String) -> Boolean) {
        val field = EditText(host).apply {
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(64))
            setText(current)
            selectAll()
        }
        val dialog = AlertDialog.Builder(host).setTitle(title).setView(field)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (apply(field.text.toString().trim())) { save(); dialog.dismiss() }
            else field.error = t("Invalid value", "Valor inválido")
        }
    }

    private fun showHistory() {
        val local=LocalData(host)
        val items=local.history()
        if(!data.optBoolean("history") || items.isEmpty()) {
            val reason=if(data.optBoolean("history")) t("No calculations yet","Nenhum cálculo")
                else t("Calculation history is off","Histórico desativado")
            Toast.makeText(host,reason,Toast.LENGTH_SHORT).show()
            return
        }
        val clear=t("Clear history","Limpar histórico")
        menu(t("History","Histórico"),items+clear) { i ->
            if(i==items.size) confirm(clear) { notify("clear") }
            else menu(items[i],listOf(t("Restore","Restaurar"),t("Delete","Excluir"))) { choice ->
                if(choice==0) notify("restore:"+items[i].substringBefore(" = "))
                else { local.removeEntry(items[i]); notify("preferences") }
            }
        }
    }

    fun show(labels: Map<String,String>, currencies: String) {
        val yes = t("On", "Sim")
        val no = t("Off", "Não")
        val schemes = listOf("Default","Grayscale","Black and Red","Black and Green","Black and Orange")
        val sizes = listOf("Compact","Standard","Large")
        val translated = mapOf("Default" to "Padrão","Grayscale" to "Escala de cinza",
            "Black and Red" to "Preto e vermelho","Black and Green" to "Preto e verde",
            "Black and Orange" to "Preto e laranja","Compact" to "Compacto",
            "Standard" to "Normal","Large" to "Grande","Metric" to "Métrico")
        fun display(value: String) = t(value, translated[value] ?: value)
        val rows = listOf(
            t("Favorites, aliases and tags","Favoritos, atalhos e etiquetas"),
            t("Search commands","Comandos de busca"),
            t("Units","Unidades")+" · "+display(data.optString("units","Metric")),
            t("Currency","Moeda")+" · "+data.optString("currency","BRL"),
            t("Time zone","Fuso horário")+" · "+data.optString("zone","").ifBlank { "Local" },
            t("Color scheme","Cores")+" · "+display(data.optString("scheme","Default")),
            t("Entry size","Tamanho dos resultados")+" · "+display(data.optString("size","Standard")),
            t("Calculation history","Histórico de cálculos")+" · "+if(data.optBoolean("history")) yes else no,
            t("View history","Ver histórico"),
            t("Reset app ranking","Redefinir classificação"),
            t("Quick Settings tile","Botão de configurações rápidas"),
            t("Date format","Formato de data")+" · "+data.optString("dateFormat","MM-DD-YY"),
            t("Time format","Formato de hora")+" · "+data.optString("timeFormat","24 h"),
            t("Floating window","Janela flutuante")+" · "+if(data.optBoolean("floating")) yes else no
        )
        val seconds=data.optInt("resetSeconds",20)
        val reset=t("Clear text after inactivity","Limpar texto após inatividade")
        menu("QuickBar", rows + listOf(t("Show favorites","Ver favoritos"),
            reset+" · "+if(seconds==0) t("Off","Desligado") else "$seconds s",
            t("Offline dictionaries","Dicionários offline"), "ChatGPT")) { i ->
            fun choose(key: String, values: List<String>) = menu(rows[i], values.map { display(it.ifBlank { "Local" }) }) {
                data.put(key, values[it])
                save()
                if (key == "scheme") SearchWidget.refresh(host)
            }
            when (i) {
                0 -> {
                    val entries = labels.entries.sortedBy { it.value.lowercase() }
                    menu(rows[i], entries.map { it.value }) { app ->
                        val (id, label) = entries[app]
                        val favorites = data.optJSONObject("favorites") ?: JSONObject()
                        val aliases = data.optJSONObject("aliases") ?: JSONObject()
                        val star = if (favorites.has(id)) t("Unfavorite","Remover favorito") else t("Favorite","Favoritar")
                        menu(label, listOf(star, t("Alias","Atalho"), t("Tags","Etiquetas"))) { option ->
                            if (option == 0) {
                                if (favorites.has(id)) favorites.remove(id) else favorites.put(id,true)
                                data.put("favorites",favorites); save()
                            } else if(option==2) {
                                val tags=data.optJSONObject("tags") ?: JSONObject()
                                edit(t("Tags separated by commas","Etiquetas separadas por vírgulas"),tags.optString(id)) { raw ->
                                    val value=raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
                                    if(value.isEmpty()) tags.remove(id) else tags.put(id,value)
                                    data.put("tags",tags)
                                    true
                                }
                            } else edit(label, aliases.optString(id)) {
                                if (it.isBlank()) aliases.remove(id) else aliases.put(id,it.lowercase())
                                data.put("aliases",aliases); true
                            }
                        }
                    }
                }
                1 -> {
                    val keys = listOf("g","yt","maps","wifi","settings")
                    val commands = data.optJSONObject("commands") ?: JSONObject()
                    menu(rows[i], keys.map { it+" · "+commands.optString(it,it) }) { j ->
                        val key = keys[j]
                        edit(key,commands.optString(key,key)) { raw ->
                            val value = raw.lowercase()
                            if (value == "ai" || !value.matches(Regex("[a-z0-9_-]{1,16}")) ||
                                keys.any { it != key && commands.optString(it,it) == value }) false
                            else { commands.put(key,value); data.put("commands",commands); true }
                        }
                    }
                }
                2 -> choose("units", listOf("Metric","US"))
                3 -> choose("currency", currencies.split(" "))
                4 -> choose("zone", listOf("") + ZoneId.getAvailableZoneIds().filter { '/' in it || it == "UTC" }.sorted())
                5 -> choose("scheme",schemes)
                6 -> choose("size",sizes)
                7 -> {
                    val enabled = !data.optBoolean("history")
                    data.put("history",enabled); save()
                    if (!enabled) notify("clear")
                }
                8 -> showHistory()
                9 -> confirm(rows[i]) { notify("reset") }
                10 -> if (Build.VERSION.SDK_INT >= 33) {
                    host.getSystemService(StatusBarManager::class.java).requestAddTileService(
                        ComponentName(host, SearchTile::class.java), "QuickBar",
                        Icon.createWithResource(host, R.drawable.search),host.mainExecutor) { }
                } else Toast.makeText(host,t("Edit Quick Settings and add QuickBar","Edite os botões e adicione QuickBar"),Toast.LENGTH_LONG).show()
                11 -> choose("dateFormat", listOf("MM-DD-YY","DD-MM-YY"))
                12 -> choose("timeFormat", listOf("24 h","12 h am/pm"))
                14 -> notify("favorites")
                16 -> notify("dictionaries")
                17 -> notify("chat")
                15 -> edit(reset+" "+t("(seconds, 0 = off)","(segundos, 0 = desligado)"),seconds.toString()) { raw ->
                    val n=raw.toIntOrNull()
                    if(n!=null && n in 0..86400) { data.put("resetSeconds",n); true } else false
                }
                13 -> { data.put("floating",!data.optBoolean("floating")); save() }
            }
        }
    }
}
