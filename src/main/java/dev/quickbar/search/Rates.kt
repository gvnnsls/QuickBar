package dev.quickbar.search

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.URL
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import kotlin.math.abs

internal const val CODES="USD BRL EUR GBP JPY CAD AUD CHF CNY ARS MXN CLP COP PEN UYU INR NZD ZAR NOK SEK DKK PLN KRW RUB HKD SGD TRY AED ILS TWD IDR THB CZK HUF PHP VND SAR EGP PKR MYR BDT ISK RON BOB PYG"
internal data class Answer(val value:String="",val note:String="",val number:Double?=null,val zone:Boolean=false)
internal data class Exchange(val base:String,val dest:String,val amount:Double) {
    val pair="$base-$dest"
    companion object {
        private val codes=CODES.split(" ").toSet()
        private val aliases=mapOf("USD" to "dollar dollars dólar dólares dolar dolares $ us$",
            "BRL" to "reais real r$", "EUR" to "euro euros €","GBP" to "£ sterling","JPY" to "yen ¥")
            .flatMap { (iso,list)->list.split(" ").map{it to iso} }.toMap()
        private val pattern=Regex("""([+-]?[0-9]+(?:[.,][0-9]+)*)\s*([a-zó$€£¥]+)(?:\s+(?:in|to|em|para)\s+([a-zó$€£¥]+))?""")
        fun parse(q:String,preferred:String,pt:Boolean):Exchange? {
            val (raw,a,b)=pattern.matchEntire(q)?.destructured ?: return null
            val base=aliases[a] ?: a.uppercase()
            val dest=aliases[b] ?: b.uppercase().ifBlank{preferred}
            if(base !in codes || dest !in codes || base==dest) return null
            return Exchange(base,dest,Numbers.parse(raw,pt) ?: return null)
        }
    }
}

internal class Rates(context:Context,private val update:()->Unit) {
    private val prefs=context.getSharedPreferences("rates",0)
    private val executor=Executors.newSingleThreadExecutor()
    private val handler=Handler(Looper.getMainLooper())
    private val failures=mutableMapOf<String,Long>()
    private val pending=mutableSetOf<String>()
    private var current:String?=null
    private val stamp=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC)
    private fun fetch(req:Exchange,daily:Boolean):JSONObject? = runCatching {
        val url=if(daily) "https://api.frankfurter.dev/v2/rate/"+req.base+"/"+req.dest
            else "https://economia.awesomeapi.com.br/last/"+req.pair
        val conn=URL(url).openConnection() as HttpsURLConnection
        try {
            conn.connectTimeout=5000
            conn.readTimeout=5000
            conn.instanceFollowRedirects=false
            require(conn.responseCode==200)
            val bytes=ByteArray(16385)
            var used=0
            conn.inputStream.use { stream ->
                while(used<bytes.size) {
                    val n=stream.read(bytes,used,bytes.size-used)
                    if(n<0) break
                    used+=n
                }
            }
            require(used<bytes.size)
            val body=JSONObject(String(bytes,0,used,Charsets.UTF_8))
            val row=if(daily) body else body.getJSONObject(req.base+req.dest)
            val rate=row.getDouble(if(daily) "rate" else "bid")
            require(rate.isFinite() && rate>0)
            val date=if(daily) {
                require(row.getString("base")==req.base && row.getString("quote")==req.dest)
                java.time.LocalDate.parse(row.getString("date")).toString()
            } else stamp.format(Instant.ofEpochSecond(row.getLong("timestamp").also{require(it>0)}))
            JSONObject().put("rate",rate).put("stamp",date).put("daily",daily).put("saved",System.currentTimeMillis())
        } finally { conn.disconnect() }
    }.getOrNull()

    fun result(req:Exchange?,pt:Boolean):Answer? {
        current=req?.pair
        if(req==null) return null
        val pair=req.pair
        val entry=runCatching{JSONObject(prefs.getString(pair,"{}") ?: "{}")}.getOrDefault(JSONObject())
        val daily=entry.optBoolean("daily")
        val now=System.currentTimeMillis()
        val age=now-entry.optLong("saved")
        val stale=age<0 || age >= if(daily) 3600000L else 60000L
        val failed=(failures[pair] ?: 0)>now
        if(stale && !failed && pending.add(pair)) handler.postDelayed({
            if(current!=pair) pending.remove(pair)
            else executor.execute {
                val quote=fetch(req,false) ?: fetch(req,true)
                handler.post {
                    pending.remove(pair)
                    if(quote==null) failures[pair]=System.currentTimeMillis()+30000
                    else prefs.edit().putString(pair,quote.toString()).apply()
                    if(current==pair) update()
                }
            }
        },400)
        val value=entry.optDouble("rate")*req.amount
        if(!value.isFinite()) return Answer(note=if(failed) "Rate unavailable" else "…")
        val prefix=when(req.dest) { "USD"->"$"; "BRL"->"R$"; "EUR"->"€"; "GBP"->"£"; else->req.dest+" " }
        val source=if(daily) "Frankfurter · daily" else "AwesomeAPI · bid"
        return Answer(prefix+Numbers.format(value,pt,if(abs(value)<0.1) 4 else 2,true),
            (if(stale) "Stale · " else "")+source+" · "+entry.optString("stamp"))
    }
    fun close() {
        current=null
        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
    }
}
