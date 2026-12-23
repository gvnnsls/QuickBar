package dev.quickbar.search

import android.database.sqlite.SQLiteDatabase
import java.io.InputStream
import java.util.zip.GZIPInputStream
import org.json.JSONObject

internal object WordImporter {
    const val SCHEMA="CREATE TABLE words(lang TEXT, key TEXT, head TEXT, definition TEXT, PRIMARY KEY(lang,key,head))"

    // Replacing a language is atomic. A bad or empty file keeps the previous pack.
    fun replace(database:SQLiteDatabase,lang:String,stream:InputStream):Int {
        database.beginTransaction()
        var count=0
        try {
            database.delete("words","lang=?",arrayOf(lang))
            database.compileStatement("INSERT OR REPLACE INTO words VALUES(?,?,?,?)").use { insert ->
                stream.buffered().use { file ->
                    file.mark(2)
                    val zipped=file.read()==31 && file.read()==139
                    file.reset()
                    val input=if(zipped) GZIPInputStream(file) else file
                    input.bufferedReader().use { reader ->
                        val buffer=CharArray(8192)
                        val line=StringBuilder()
                        var total=0
                        fun add() {
                            val raw=line.toString().trim().removePrefix("\uFEFF")
                            line.setLength(0)
                            val values=if(raw.startsWith("{")) {
                                val entry=JSONObject(raw)
                                if(entry.optString("lang_code",lang)!=lang) return
                                val gloss=entry.optJSONArray("senses")?.optJSONObject(0)
                                    ?.optJSONArray("glosses")?.optString(0) ?: return
                                listOf(entry.optString("word"),gloss)
                            } else raw.split('\t',limit=2)
                            if(values.size!=2) return
                            val head=values[0].trim()
                            if(head.length !in 1..128 || values[1].isBlank()) return
                            insert.bindString(1,lang)
                            insert.bindString(2,WordPack.key(head))
                            insert.bindString(3,head)
                            insert.bindString(4,values[1].take(32000))
                            insert.executeInsert()
                            count++
                        }
                        while(true) {
                            val n=reader.read(buffer)
                            if(n<0) break
                            total+=n
                            require(total<=256*1024*1024 && !Thread.currentThread().isInterrupted)
                            for(i in 0 until n) if(buffer[i]=='\n') add() else line.append(buffer[i])
                            require(line.length<=1048576)
                        }
                        if(line.isNotEmpty()) add()
                    }
                }
            }
            require(count>0)
            database.setTransactionSuccessful()
        } finally { database.endTransaction() }
        return count
    }
}
