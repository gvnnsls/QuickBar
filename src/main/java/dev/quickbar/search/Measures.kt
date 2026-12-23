package dev.quickbar.search

import kotlin.math.*

internal object Measures {
    private data class Measure(val group:String,val symbol:String,val scale:Double,val offset:Double)
    private val units = mutableMapOf<String,Measure>()
    private fun add(group:String,symbol:String,n:Double,aliases:String,offset:Double) {
        val unit=Measure(group,symbol,n,offset)
        units[symbol.lowercase()]=unit
        for (key in aliases.split(" ")) if(key.isNotBlank()) units[key]=unit
    }
    init {
        add("length", "mm", 0.001, "millimeters milímetros", 0.0)
        add("length", "cm", 0.01, "centimeters centímetros", 0.0)
        add("length", "m", 1.0, "meter meters metre metres metro metros", 0.0)
        add("length", "km", 1000.0, "kilometers quilômetros", 0.0)
        add("length", "in", 0.0254, "inch inches polegadas", 0.0)
        add("length", "ft", 0.3048, "foot feet pés pes", 0.0)
        add("length", "yd", 0.9144, "yard yards", 0.0)
        add("length", "mi", 1609.344, "mile miles milhas", 0.0)
        add("mass", "mg", 1e-06, "", 0.0)
        add("mass", "g", 0.001, "gram grams grama gramas", 0.0)
        add("mass", "kg", 1.0, "kilogram kilograms quilo quilos kilo kilos kg", 0.0)
        add("mass", "lb", 0.45359237, "lbs pound pounds libra libras", 0.0)
        add("mass", "oz", 0.028349523125, "ounce ounces", 0.0)
        add("mass", "st", 6.35029318, "stone", 0.0)
        add("mass", "t", 1000.0, "tonne tonnes toneladas", 0.0)
        add("temperature", "°C", 1.0, "c celsius", 273.15)
        add("temperature", "°F", 0.5555555555555556, "f fahrenheit", 459.67)
        add("temperature", "K", 1.0, "kelvin", 0.0)
        add("area", "m²", 1.0, "m2", 0.0)
        add("area", "cm²", 0.0001, "cm2", 0.0)
        add("area", "km²", 1000000.0, "km2", 0.0)
        add("area", "ft²", 0.09290304, "ft2 sqft", 0.0)
        add("area", "ha", 10000.0, "hectares", 0.0)
        add("area", "ac", 4046.8564224, "acres acre", 0.0)
        add("volume", "mL", 0.001, "mililitros", 0.0)
        add("volume", "L", 1.0, "liter liters litre litres litro litros", 0.0)
        add("volume", "US gal", 3.785411784, "gal gallon gallons usgal", 0.0)
        add("volume", "imp gal", 4.54609, "impgal", 0.0)
        add("volume", "cup", 0.2365882365, "cups", 0.0)
        add("volume", "tsp", 0.00492892159375, "teaspoons", 0.0)
        add("volume", "m³", 1000.0, "m3", 0.0)
        add("speed", "km/h", 1.0, "kmh kph", 0.0)
        add("speed", "mph", 1.609344, "", 0.0)
        add("speed", "m/s", 3.6, "mps", 0.0)
        add("speed", "kn", 1.852, "knots knot", 0.0)
        add("storage", "B", 1.0, "byte bytes", 0.0)
        add("storage", "KB", 1000.0, "", 0.0)
        add("storage", "MB", 1000000.0, "", 0.0)
        add("storage", "GB", 1000000000.0, "", 0.0)
        add("storage", "TB", 1000000000000.0, "", 0.0)
        add("storage", "KiB", 1024.0, "", 0.0)
        add("storage", "MiB", 1048576.0, "", 0.0)
        add("storage", "GiB", 1073741824.0, "", 0.0)
        add("storage", "TiB", 1099511627776.0, "", 0.0)
        add("energy", "J", 1.0, "joules", 0.0)
        add("energy", "kJ", 1000.0, "", 0.0)
        add("energy", "cal", 4.184, "calories", 0.0)
        add("energy", "kcal", 4184.0, "", 0.0)
        add("energy", "kWh", 3600000.0, "", 0.0)
        add("pressure", "Pa", 1.0, "", 0.0)
        add("pressure", "kPa", 1000.0, "", 0.0)
        add("pressure", "bar", 100000.0, "", 0.0)
        add("pressure", "psi", 6894.757293, "", 0.0)
        add("pressure", "atm", 101325.0, "", 0.0)
        add("angle", "rad", 1.0, "radians", 0.0)
        add("angle", "°", 0.017453292519943295, "deg degrees graus", 0.0)
        add("fuel", "km/L", 1.0, "", 0.0)
        add("fuel", "mpg", 0.4251437074, "usmpg", 0.0)
        add("fuel", "L/100km", 100.0, "", 0.0)
        add("frequency", "Hz", 1.0, "", 0.0)
        add("frequency", "kHz", 1000.0, "", 0.0)
        add("frequency", "MHz", 1000000.0, "", 0.0)
        add("frequency", "GHz", 1000000000.0, "", 0.0)
        add("power", "W", 1.0, "watt watts", 0.0)
        add("power", "kW", 1000.0, "", 0.0)
        add("power", "hp", 745.6998716, "horsepower", 0.0)
        add("time", "ms", 0.001, "milliseconds", 0.0)
        add("time", "s", 1.0, "sec secs second seconds segundos segundo", 0.0)
        add("time", "min", 60.0, "mins minute minutes minuto minutos", 0.0)
        add("time", "h", 3600.0, "hr hrs hour hours hora horas", 0.0)
        add("time", "d", 86400.0, "day days dia dias", 0.0)
        add("time", "wk", 604800.0, "week weeks semanas", 0.0)
    }

    private val term=Regex("""([+-]?)\s*(\d+(?:[.,]\d+)*)\s*(l/100km|[a-z°áéíóúâêôãõç/]+(?:[²³]|[23](?![0-9a-z]))?)""")
    private val split=Regex("""\s+(?:to|in|em|para|as)\s+""")
    private val defaults=mapOf("mass" to listOf("kg","lb"),"length" to listOf("m","ft"),
        "speed" to listOf("km/h","mph"),"temperature" to listOf("°c","°f"),
        "volume" to listOf("l","usgal"),"area" to listOf("m²","ft²"))

    fun evaluate(query:String,pt:Boolean,us:Boolean):String {
        var text=query.trim().lowercase().removePrefix("convert ").removePrefix("converter ")
            .replace(" in to ","in to ").replace(" in em ","in em ").replace(" in in ","in in ")
            .replace("us gal","usgal").replace("imp gal","impgal").replace('−','-')
        val sep=split.findAll(text).lastOrNull()
        var dest=""
        if(sep!=null) {
            dest=text.substring(sep.range.last+1)
            if(dest !in units) return ""
            text=text.substring(0,sep.range.first)
        }
        val duration=units[dest]?.group=="time" || "min" in text || ('h' in text && "mph" !in text && "km/h" !in text)
        var group=""
        var symbol=""
        var total=0.0
        var index=0
        var count=0
        var sign=1
        for(match in term.findAll(text)) {
            if(text.substring(index,match.range.first).isNotBlank()) return ""
            index=match.range.last+1
            val (op,raw,key)=match.destructured
            val unit=units[if(key=="m" && duration) "min" else key] ?: return ""
            if(count>0 && (group!=unit.group || group=="temperature" || group=="fuel")) return ""
            group=unit.group
            symbol=unit.symbol
            count++
            if(op.isNotEmpty()) sign=if(op=="-") -1 else 1
            val n=(Numbers.parse(raw,pt) ?: return "")*sign
            if(group=="fuel" && n<=0) return ""
            total+=if(symbol=="L/100km") 100/n else (n+unit.offset)*unit.scale
        }
        if(index!=text.length || count==0 || !total.isFinite() || group=="temperature" && total < -1e-7) return ""
        if(dest.isEmpty()) {
            if(group=="time") return if(count==1 && symbol=="h") Numbers.format(total/60,pt)+" min" else duration(total,pt)
            if(count==1) {
                val choices=defaults[group] ?: return ""
                val preferred=if(us) 1 else 0
                dest=if(units[choices[preferred]]?.symbol==symbol) choices[1-preferred] else choices[preferred]
            } else dest=when(group) {
                "length"->if(abs(total)>=1000) "km" else "m"
                "mass"->"kg"
                else->units.values.first { it.group==group }.symbol.lowercase()
            }
        }
        val target=units[if(dest=="m" && group=="time") "min" else dest] ?: return ""
        if(target.group!=group) return ""
        var result=if(target.symbol=="L/100km") 100/total else total/target.scale-target.offset
        if(group=="temperature" && abs(result)<1e-7) result=0.0
        if(!result.isFinite()) return ""
        if(target.symbol=="ft" && result>0) {
            val inches=round(result*1200)/100
            return floor(inches/12).toLong().toString()+" ft "+Numbers.format(inches%12,pt,2)+" in"
        }
        val value=if(result!=0.0 && abs(result)<1e-8) result.toString() else Numbers.format(result,pt,if(abs(result)>=1) 2 else 8)
        return value+" "+target.symbol
    }

    private fun duration(seconds:Double,pt:Boolean):String {
        var left=abs(seconds)
        val parts=mutableListOf<String>()
        for((size,label) in listOf(86400 to "d",3600 to "h",60 to "min")) {
            if(left>=size) {
                parts.add(floor(left/size).toLong().toString()+" "+label)
                left%=size
            }
        }
        if(left>0 || parts.isEmpty()) parts.add(Numbers.format(left,pt)+" s")
        return (if(seconds<0) "-" else "")+parts.joinToString(" ")
    }
}
