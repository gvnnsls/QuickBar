package dev.quickbar.search

import java.io.DataInputStream
import java.io.InputStream
import java.util.Locale
import java.text.Normalizer
import java.util.zip.GZIPInputStream

internal data class Meaning(val language:String, val word:String, val definition:String)

internal object WordPack {
    private val marks=Regex("\\p{M}+")
    fun key(word:String)=Normalizer.normalize(word.trim().lowercase(),Normalizer.Form.NFD).replace(marks,"")
    private fun DataInputStream.advance(count:Int) {
        var left=count
        while(left>0) {
            val n=skipBytes(left)
            require(n>0)
            left-=n
        }
    }

    // Only read and inflate the requested bucket. Each pack has 513 big-endian offsets.
    fun lookup(stream:InputStream,language:String,word:String):Meaning? {
        val key=key(word)
        val bucket=key.hashCode() and 511
        val input=DataInputStream(stream)
        input.advance(bucket*4)
        val start=input.readInt()
        val size=input.readInt()-start
        require(size in 1..1048576)
        input.advance(start-4*(bucket+2))
        val compressed=ByteArray(size)
        input.readFully(compressed)
        var fallback:Meaning?=null
        GZIPInputStream(compressed.inputStream()).bufferedReader().useLines { lines ->
            for(line in lines) {
                if(!line.startsWith("$key\t")) continue
                val (_,head,definition)=line.split('\t',limit=3)
                val result=Meaning(language,head,definition.replace('\u2028','\n'))
                if(head.equals(word,true)) return result
                if(fallback==null) fallback=result
            }
        }
        return fallback
    }

    // The bundled English reference is used only if no selected local pack
    // contains the word. Never change languages for an explicit lookup.
    fun resolve(languages:List<String>, local:(String)->Meaning?, english:()->Meaning?):List<Meaning> {
        val hits=languages.asSequence().mapNotNull(local).take(5).toList()
        return if(hits.isEmpty() && "en" in languages) listOfNotNull(english()) else hits
    }

    private val codes=Locale.getISOLanguages().toSet()
    private val command=Regex("""^(?:def|define|dict|dicionário|dicionario|defina|significado)\s+(.+)$""")
    fun request(query:String,active:List<String>):Pair<String,List<String>>? {
        val value=command.matchEntire(query)?.groupValues?.get(1)?.trim() ?: return null
        val lang=value.substringBefore(' ')
        return if((lang in active || lang in codes) && ' ' in value) value.substringAfter(' ').trim() to listOf(lang)
            else value to active
    }
}
