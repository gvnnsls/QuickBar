package dev.quickbar.search

import android.app.AlertDialog
import android.content.*
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.Executors

internal class Dictionaries(private val host:SearchActivity) {
    private val pt=Locale.getDefault().language=="pt"
    private fun t(en:String,br:String)=if(pt) br else en
    private val io=Executors.newSingleThreadExecutor()
    private val defaults=listOf("en","pt")
    private val store=host.getSharedPreferences("dictionary_packs",0)
    private val db=object:SQLiteOpenHelper(host.applicationContext,"words.db",null,1) {
        override fun onCreate(db:SQLiteDatabase) {
            db.execSQL(WordImporter.SCHEMA)
        }
        override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int) {}
    }
    private val configured:List<String> by lazy {
        val locales=host.resources.configuration.locales
        val result=mutableSetOf<String>()
        for(i in 0 until locales.size()) result.add(locales[i].language)
        val ime=host.getSystemService(InputMethodManager::class.java)
        for(method in ime.enabledInputMethodList) {
            for(sub in ime.getEnabledInputMethodSubtypeList(method,true)) {
                @Suppress("DEPRECATION")
                val tag=sub.languageTag.ifBlank {sub.locale.replace('_','-')}
                result.add(Locale.forLanguageTag(tag).language)
            }
        }
        result.filter { it.matches(Regex("[a-z]{2,3}")) && it!="und" }
    }
    fun active():List<String> {
        val installed=store.all.keys
        return (configured.filter { it in installed }+installed+"en").distinct()
    }
    fun available(lang:String)=lang=="en" || store.contains(lang)

    fun lookup(word:String,languages:List<String>,callback:(List<Meaning>)->Unit) =
        io.submit {
            val results=WordPack.resolve(languages, { lang ->
                if(!store.contains(lang) || Thread.currentThread().isInterrupted) null
                else runCatching {
                    db.readableDatabase.rawQuery(
                        "SELECT head,definition FROM words WHERE lang=? AND key=? ORDER BY head=? DESC LIMIT 1",
                        arrayOf(lang,WordPack.key(word),word)
                    ).use { if(it.moveToFirst()) Meaning(lang,it.getString(0),it.getString(1)) else null }
                }.getOrNull()
            }, {
                host.assets.openFd("dictionaries/en.qbd").use { asset ->
                    asset.createInputStream().use { WordPack.lookup(it,"en",word) }
                }
            })
            host.runOnUiThread { if(!host.isDestroyed) callback(results) }
        }

    fun details(value:Meaning) {
        AlertDialog.Builder(host).setTitle(value.word+" · "+value.language.uppercase())
            .setMessage(value.definition)
            .setPositiveButton(android.R.string.copy) { _,_ ->
                host.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(value.word,value.definition))
            }.setNegativeButton(android.R.string.cancel,null).show()
    }

    fun settings(lookup:(String)->Unit) {
        val languages=(configured+defaults+active()).distinct()
        val rows=languages.map { lang ->
            val state=when {
                store.contains(lang) -> t("Installed","Instalado")
                lang=="en" -> t("Fallback","Alternativa")
                else -> t("Import","Importar")
            }
            Locale.forLanguageTag(lang).displayLanguage+" · "+state
        }
        AlertDialog.Builder(host).setTitle(t("Offline dictionaries","Dicionários offline"))
            .setItems((rows+t("Import another language","Importar outro idioma")).toTypedArray()) { _,index ->
                when(val lang=languages.getOrNull(index)) {
                    null -> chooseLanguage()
                    else -> if(!available(lang)) importDialog(lang) else {
                        val actions=mutableListOf(t("Look up","Pesquisar"),t("Manage pack","Gerenciar pacote"))
                        if(lang=="en") actions.add(t("English source","Fonte em inglês"))
                        AlertDialog.Builder(host).setTitle(rows[index])
                            .setItems(actions.toTypedArray()) { _,choice ->
                                when(choice) {
                                    0 -> lookup(lang)
                                    1 -> importDialog(lang)
                                    2 -> AlertDialog.Builder(host).setTitle("Open English Wordnet")
                                        .setMessage(host.assets.open("dictionaries/en.txt").bufferedReader().use { it.readText() })
                                        .setPositiveButton(android.R.string.ok,null).show()
                                }
                            }.show()
                    }
                }
            }.setNegativeButton(android.R.string.cancel,null).show()
    }
    private fun chooseLanguage() {
        val known=(configured+defaults+active()).toSet()
        val choices=Locale.getISOLanguages().filter { it !in known }.sortedBy { Locale.forLanguageTag(it).displayLanguage }
        AlertDialog.Builder(host).setTitle(t("Language","Idioma"))
            .setItems(choices.map { Locale.forLanguageTag(it).displayLanguage }.toTypedArray()) { _,i->importDialog(choices[i]) }.show()
    }
    fun importDialog(lang:String) {
        val dialog=AlertDialog.Builder(host).setTitle(Locale.forLanguageTag(lang).displayLanguage)
            .setMessage(t("Choose a UTF-8 TSV file (word, tab, definition) or a single-language Wiktextract JSONL file. Gzip is supported.",
                "Escolha um arquivo TSV UTF-8 (palavra, tabulação, definição) ou JSONL do Wiktextract de um idioma. Aceita gzip."))
            .setPositiveButton(t("Choose file","Escolher arquivo")) { _,_->host.pickDictionary(lang) }
            .setNegativeButton(android.R.string.cancel,null)
        if(store.contains(lang)) dialog.setNeutralButton(t("Remove","Remover")) { _,_->
            io.execute {
                db.writableDatabase.delete("words","lang=?",arrayOf(lang))
                store.edit().remove(lang).apply()
                host.runOnUiThread { if(!host.isDestroyed) host.packsChanged() }
            }
        }
        dialog.show()
    }

    fun importFile(lang:String,uri:Uri) {
        if(!lang.matches(Regex("[a-z]{2,3}"))) return
        Toast.makeText(host,t("Importing dictionary","Importando dicionário"),Toast.LENGTH_SHORT).show()
        io.execute {
            val result=runCatching {
                val count=requireNotNull(host.contentResolver.openInputStream(uri)).use {
                    WordImporter.replace(db.writableDatabase,lang,it)
                }
                store.edit().putInt(lang,count).apply()
                count
            }
            host.runOnUiThread {
                if(!host.isDestroyed) {
                    if(result.isSuccess) host.packsChanged()
                    Toast.makeText(host,result.fold(
                    { "$it "+t("entries imported","entradas importadas") },
                    { t("Import failed. Check the file format and language.","Falha ao importar. Confira o formato e o idioma.") }
                ),Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    fun close() {
        io.execute { db.close() }
        io.shutdown()
    }
}
