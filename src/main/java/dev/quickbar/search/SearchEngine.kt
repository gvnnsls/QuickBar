package dev.quickbar.search

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import org.json.JSONObject

internal class SearchEngine(private val rates:Rates) {
    val calculator=Calculator()
    private val urls=mapOf(
        "g" to ("Google" to "https://www.google.com/search?q="),
        "yt" to ("YouTube" to "https://www.youtube.com/results?search_query="),
        "maps" to ("Maps" to "https://www.google.com/maps/search/?api=1&query=")
    )
    fun command(text:String, options:JSONObject):Pair<String,Intent>? {
        val word=text.substringBefore(' ').lowercase()
        val args=text.substringAfter(' ',"").trim()
        val aliases=options.optJSONObject("commands")
        fun matches(key:String)=word==(aliases?.optString(key,key) ?: key)
        if(args.isEmpty()) {
            if(matches("wifi")) return "Wi-Fi" to Intent(Settings.ACTION_WIFI_SETTINGS)
            if(matches("settings")) return "Android" to Intent(Settings.ACTION_SETTINGS)
        } else for((key,url) in urls) {
            if(matches(key)) return (url.first+"  ·  "+args) to Intent(Intent.ACTION_VIEW,Uri.parse(url.second+Uri.encode(args)))
        }
        return null
    }
    fun resolve(q:String,options:JSONObject,timeResult:String?):Answer? {
        val pt=Numbers.portuguese(q)
        rates.result(Exchange.parse(q,options.optString("currency","BRL"),pt),pt)?.let{return it}
        if(q.isEmpty()) return null
        if(q.any(Char::isDigit)) {
            val units=Measures.evaluate(q,pt,options.optString("units")=="US")
            if(units.isNotEmpty()) return Answer(units)
        }
        if(' ' in q || ':' in q) {
            if(timeResult==null && TimeQueries.isConversion(q)) return null
            val time=timeResult ?: TimeQueries.evaluate(q,options.optString("zone"),dayFirst=options.optString("dateFormat")=="DD-MM-YY",
                twelveHour=options.optString("timeFormat")=="12 h am/pm")
            if(time.startsWith("Time skipped")) return Answer(note=time)
            if(time.isNotEmpty()) return Answer(time,zone=time.startsWith("("))
        }
        val result=calculator.evaluate(q,pt)
        if(result.isEmpty()) return null
        val number=result.toDoubleOrNull() ?: return Answer(note=result)
        return Answer(if('E' in result) result else Numbers.format(number,pt,10),number=number)
    }
}
