package dev.quickbar.search

import java.time.*
import org.junit.Test
import org.junit.Assert.assertEquals

class TimeQueriesTest {
    @Test fun bothClockFormats() {
        val clock = Clock.fixed(Instant.parse("2026-07-15T12:00:00Z"), ZoneOffset.UTC)
        for (zone in ZoneId.getAvailableZoneIds().filter { '/' in it } +
            listOf("BRT","PST","Tokyo","UTC+05:30","London","New York","São Paulo","JST","AEST")) {
            val a = TimeQueries.evaluate("15 $zone to UTC","",clock)
            val b = TimeQueries.evaluate("3 pm $zone to UTC","",clock)
            assertEquals(zone,a,b)
            org.junit.Assert.assertTrue("$zone returned $a",a.startsWith("(+00:00)"))
            assertEquals(zone,TimeQueries.evaluate("00:15 UTC to $zone","",clock),
                TimeQueries.evaluate("12:15 am UTC to $zone","",clock))
        }
    }

    @Test fun displayFormats() {
        val input = "2026-12-19 10 pm UTC to BRT"
        assertEquals("(-03:00) 19:00 12-19-26", TimeQueries.evaluate(input,""))
        assertEquals("(-03:00) 07:00 pm 19-12-26", TimeQueries.evaluate(input,"",dayFirst=true,twelveHour=true))
        assertEquals("(+00:00) 12:00 am 12-20-26", TimeQueries.evaluate("2026-12-19 21 BRT to UTC","",twelveHour=true))
        assertEquals("(+00:00) 12:00 pm 12-19-26", TimeQueries.evaluate("2026-12-19 9 BRT to UTC","",twelveHour=true))
    }

    @Test fun ambiguity() {
        val options = TimeQueries.evaluate("9 pm IST to CST","").lines()
        assertEquals(3, options.size)
        org.junit.Assert.assertTrue(options.first().endsWith("India → US Central"))
        assertEquals(TimeQueries.evaluate("9 pm JST to BRT",""),TimeQueries.evaluate("21 JST to BRT",""))
    }

    @Test fun fixedClock() {
        val clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        for ((input, expected) in mapOf(
            "9 pm utc to brt" to "(-03:00) 18:00 01-01-26",
            "15 brt to pst" to "(-08:00) 10:00 12-31-25 · Pacific\n(+08:00) 02:00 01-01-26 · Philippines",
            "2026-07-15 15 BRT to PST" to "(-08:00) 10:00 07-15-26 · Pacific\n(+08:00) 02:00 07-16-26 · Philippines",
            "2026-07-15 15 BRT to Los Angeles" to "(-07:00) 11:00 07-15-26",
            "1 kg to lb" to "", "10 usd to brl" to "",
            "today + 45 days" to "2026-02-15",
            "23:30 + 90 min" to "01:00 (+1 d)",
            "14:30 + 1h30m" to "16:00", "9:00 to 17:30" to "8 h 30 min",
            "2026-01-15 09:00 New York to São Paulo" to "(-03:00) 11:00 01-15-26",
            "2026-07-15 09:00 New York to São Paulo" to "(-03:00) 10:00 07-15-26",
            "2026-07-15 23:30 UTC to Tokyo" to "(+09:00) 08:30 07-16-26",
            "now in Kathmandu" to "(+05:45) 05:45 01-01-26",
            "agora em India" to "(+05:30) 05:30 01-01-26",
            "2026-03-08 02:30 New York to UTC" to "Time skipped by DST",
            "2026-11-01 01:30 America/New_York to UTC" to "(+00:00) 05:30 11-01-26 · UTC-04:00\n(+00:00) 06:30 11-01-26 · UTC-05:00",
            "9am CST to UTC" to "(+00:00) 15:00 12-31-25 · US Central\n(+00:00) 01:00 01-01-26 · China\n(+00:00) 14:00 12-31-25 · Cuba", "25:00 + 1h" to ""
        )) assertEquals(input, expected, TimeQueries.evaluate(input, "", clock))
    }
}
