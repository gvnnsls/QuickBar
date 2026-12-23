package dev.quickbar.search

import org.junit.Test
import org.junit.Assert.*

class QueryTest {
    @Test fun packagedWords() {
        fun lookup(lang:String,q:String)=java.io.File("src/main/assets/dictionaries/$lang.qbd")
            .inputStream().use { WordPack.lookup(it,lang,q) }
        assertTrue(lookup("en","computer")!!.definition.lines().size>=2)
        val pt=Meaning("pt","casa","moradia")
        assertEquals(listOf(pt), WordPack.resolve(listOf("pt","en"),{ if(it=="pt") pt else null },{ error("unneeded fallback") }))
        assertEquals("en", WordPack.resolve(listOf("pt","en"),{null},{lookup("en","house")}).single().language)
        assertTrue(WordPack.resolve(listOf("pt"),{null},{error("unexpected English")}).isEmpty())
        assertEquals("casa" to listOf("pt"), WordPack.request("def pt casa",listOf("en")))
        assertEquals("cafe",WordPack.key(" Café "))
        assertNull(lookup("en","zzznotaword"))
        assertEquals("casa" to listOf("pt"),WordPack.request("def pt casa",listOf("en","pt")))
        assertEquals("house" to listOf("en","pt"),WordPack.request("define house",listOf("en","pt")))
    }
    @Test fun tagsAndTimeout() {
        val c=Catalog()
        c.replace(mapOf("a" to "Maps","b" to "Mail","c" to "Maps Pro","d" to "Travel"),
            {""},{if(it=="d") 3 else 0},{if(it=="b" || it=="d") "office, MÁPS" else ""})
        assertEquals(listOf("d","b","a","c"),c.find(" maps ").map { it.id })
        assertEquals(listOf("d","b"),c.taggedFirst("Maps",c.find("maps")).first.map { it.id })
        assertEquals(listOf("a","c"),c.find("map").map { it.id })
        assertEquals(listOf("d","b"),c.find("office").map{it.id})
        assertEquals(1L,IdleReset.remaining(20,19999))
        assertEquals(0L,IdleReset.remaining(20,20001))
        assertNull(IdleReset.remaining(0,99999))
    }
    @Test fun ranking() {
        val catalog=Catalog()
        val labels=mapOf("a" to "Spot","b" to "Spotlight","c" to "My Spot","d" to "Super Point","e" to "Çafé","f" to "Other")
        catalog.replace(labels,{if(it=="f") "music" else ""},{if(it=="b") 5 else 0})
        assertEquals(5,catalog.find("").size)
        assertEquals("b",catalog.find(" ").first().id)
        assertEquals(listOf("a","b","c","d"),catalog.find(" SPOT ").map{it.id})
        assertEquals("f",catalog.find("music").single().id)
        assertEquals("e",catalog.find("cafe").single().id)
        assertEquals("d",catalog.find(""){it=="d"}.single().id)
    }
    @Test fun numbersAndCurrency() {
        val calc=Calculator()
        calc.previous=21.0
        assertEquals("42",calc.evaluate("ans * 2",false))
        assertEquals("",calc.evaluate("(".repeat(30)+"1"+")".repeat(30),false))
        assertEquals("1.500 g",Measures.evaluate("1,5 kg em gramas",true,false))
        assertEquals(Exchange("USD","BRL",1.5),Exchange.parse("1,5 dólar em reais","EUR",true))
        assertEquals(Exchange("USD","BRL",2.0),Exchange.parse("2 usd","BRL",false))
        assertNull(Exchange.parse("10 abc to usd","BRL",false))
        assertNull(Exchange.parse("2 usd","USD",false))
    }
    @Test fun cases() {
        for ((q,expected) in mapOf(
            "12 × 8 + 5" to "101",
            "(25+15)÷2" to "20",
            "1.5 × 60" to "90",
            " 0.1 + 0.2 " to "0.3",
            "-(3 - 5) * 2" to "4",
            "3/-2" to "-1.5",
            "1,25+2" to "3.25",
            "1/0" to "Cannot divide by zero",
            "8/4/2" to "1",
            "15% of 250" to "37.5",
            "150 + 10%" to "165",
            "250-15%" to "212.5",
            "2^3^2" to "512",
            "-2^2" to "-4",
            "sqrt(144)" to "12",
            "1.25e-3" to "0.00125",
            "sin(pi/2)" to "1",
            "cos(90°)" to "0",
            "log(100)" to "2",
            "sen(30°)" to "0.5",
            "1,234.50+2" to "1236.5",
            "1.234,50+2" to "1236.5",
            "1 +" to "",
            "1 2" to "",
            "abc" to "",
            "(2" to "",
            "2(3)" to "",
            "" to "",
            "1..2" to "",
            "2/" to "",
            "OS.execute()" to "",
        )) assertEquals(q,expected,Calculator().evaluate(q,false))
    }
    @Test fun conversions() {
        for ((q,expected) in mapOf(
            "49 min + 13 min" to "1 h 2 min",
            "2h30m - 45m" to "1 h 45 min",
            "1.5 hours" to "90 min",
            "75 kg to lb" to "165.35 lb",
            "32 F to C" to "0 °C",
            "180 cm to ft" to "5 ft 10.87 in",
            "12 in to cm" to "30.48 cm",
            "2 miles + 500 m" to "3.72 km",
            "5 ft 10 in to cm" to "177.8 cm",
            "1 l to ml" to "1,000 mL",
            "1 imp gal to L" to "4.55 L",
            "1 m2 to ft2" to "10.76 ft²",
            "100 km/h to mph" to "62.14 mph",
            "1 GB to MB" to "1,000 MB",
            "1 GiB to MiB" to "1,024 MiB",
            "1 kcal to j" to "4,184 J",
            "1 atm to pa" to "101,325 Pa",
            "180 deg to rad" to "3.14 rad",
            "10 l/100km to km/l" to "10 km/L",
            "1 GHz to MHz" to "1,000 MHz",
            "1 hp to W" to "745.7 W",
            "1 kg to km" to "",
            "2m+3kg" to "",
            "1 oz to L" to "",
            "1m to cm" to "100 cm",
        )) assertEquals(q,expected,Measures.evaluate(q,false,false))
    }
}
