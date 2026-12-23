package dev.quickbar.search

import java.time.*
import java.time.format.DateTimeFormatter
import java.text.Normalizer

internal object TimeQueries {
    private val aliases = mapOf(
        "brasilia" to "America/Sao_Paulo", "rio de janeiro" to "America/Sao_Paulo",
        "nyc" to "America/New_York", "londres" to "Europe/London", "toquio" to "Asia/Tokyo",
        "lisboa" to "Europe/Lisbon", "india" to "Asia/Kolkata", "nepal" to "Asia/Kathmandu",
        "la" to "America/Los_Angeles", "sf" to "America/Los_Angeles",
        "california" to "America/Los_Angeles"
    )
    // Fallback for abbreviations supplied by the local zone database.
    private val abbreviations by lazy {
        val formatter = DateTimeFormatter.ofPattern("z", java.util.Locale.ENGLISH)
        val seen = mutableMapOf<String,MutableSet<ZoneOffset>>()
        val year = Year.now().value
        for (id in ZoneId.getAvailableZoneIds()) {
            val zone = ZoneId.of(id)
            for (month in listOf(1,4,7,10)) {
                val at = LocalDate.of(year,month,15).atStartOfDay(zone)
                val label = formatter.format(at).lowercase()
                if (label.all { it in 'a'..'z' }) seen.getOrPut(label) { mutableSetOf() }.add(at.offset)
            }
        }
        seen
    }
    private val zoneIds by lazy { ZoneId.getAvailableZoneIds().associateBy { key(it) } }
    private val zones by lazy {
        ZoneId.getAvailableZoneIds().filter { '/' in it }.sorted().groupBy { key(it.substringAfterLast('/')) }
    }
    private val marks = Regex("\\p{M}+")
    private fun key(s: String) = Normalizer.normalize(s.lowercase().replace('_',' '), Normalizer.Form.NFD)
        .replace(marks, "").trim()
    private fun options(name: String, local: ZoneId): List<ZoneCodes.Choice> {
        val k = key(name)
        fun one(zone: ZoneId) = listOf(ZoneCodes.Choice(zone))
        if (k == "" || k == "local") return one(local)
        ZoneCodes.lookup(k)?.let { return it }
        aliases[k]?.let { return one(ZoneId.of(it)) }
        zoneIds[k]?.let { return one(ZoneId.of(it)) }
        if (k.matches(Regex("((utc|gmt))?[+-]\\d{1,2}(:?\\d{2})?"))) return one(ZoneId.of(k.uppercase()))
        zones[k]?.let { ids ->
            return ids.map { ZoneCodes.Choice(ZoneId.of(it), if (ids.size > 1) it else "") }.take(3)
        }
        if (k.length !in 3..6 || !k.all { it.isLetter() }) return emptyList()
        val offsets = abbreviations[k].orEmpty().sortedBy { it.totalSeconds }
        return offsets.take(3).map { ZoneCodes.Choice(it, if (offsets.size > 1) it.toString() else "") }
    }

    private val dateMath = Regex("""(today|hoje|tomorrow|amanhã|\d{4}-\d\d-\d\d)\s*([+-])\s*(\d{1,5})\s*(days?|dias?|d|weeks?|semanas?|months?|meses|years?|anos?)""")
    private val clockMath = Regex("""(\d{1,2}:\d\d)\s*([+-])\s*(.+)""")
    private val interval = Regex("""(\d{1,2}:\d\d)\s+(?:to|até|a)\s+(\d{1,2}:\d\d)""")
    private val offset = Regex("""(\d{1,6})\s*(hours?|horas?|h|minutes?|minutos?|mins?|m|segundos?|seconds?|s)""")
    private val conversion = Regex("""(?:(\d{4}-\d\d-\d\d)\s+)?(now|agora|\d{1,2}(?::\d\d)?(?:\s*[ap]m)?)\s+(?:(.+?)\s+)?(?:to|in|em|para)\s+(.+)""")
    private val dates = listOf("MM-dd-yy", "dd-MM-yy").map { DateTimeFormatter.ofPattern(it) }
    private val times = listOf("HH:mm", "hh:mm a").map { DateTimeFormatter.ofPattern(it, java.util.Locale.US) }
    private val utcOffset = DateTimeFormatter.ofPattern("xxx")
    private fun time(raw: String): LocalTime {
        val suffix = raw.takeLast(2)
        val twelve = suffix == "am" || suffix == "pm"
        val s = if (twelve) raw.dropLast(2).trim() else raw
        var hour = s.substringBefore(':').toInt()
        if (twelve) {
            require(hour in 1..12)
            hour = hour % 12 + if (suffix == "pm") 12 else 0
        }
        return LocalTime.of(hour, s.substringAfter(':',"0").toInt())
    }
    fun isConversion(query:String)=conversion.matches(query)

    fun evaluate(input: String, defaultZone: String, clock: Clock = Clock.systemDefaultZone(),
                 dayFirst: Boolean = false, twelveHour: Boolean = false): String {
        if (input.length > 128) return ""
        if (input.none { it.isDigit() } && !input.startsWith("now",true) && !input.startsWith("agora",true)) return ""
        return try {
            compute(input.trim().lowercase(), defaultZone, clock, dayFirst, twelveHour)
        } catch (_: DateTimeException) { "" } catch (_: IllegalArgumentException) { "" }
    }

    private fun compute(text: String, defaultZone: String, clock: Clock, dayFirst: Boolean, twelveHour: Boolean): String {
        val local = if (defaultZone.isBlank()) clock.zone else options(defaultZone, clock.zone).firstOrNull()?.zone ?: clock.zone
        val today = LocalDate.now(clock.withZone(local))
        dateMath.matchEntire(text)?.let {
            val (start, sign, amount, unit) = it.destructured
            val date = when (start) {
                "today","hoje" -> today
                "tomorrow","amanhã" -> today.plusDays(1)
                else -> LocalDate.parse(start)
            }
            val n = (sign + amount).toLong()
            return when (unit.first()) {
                's','w' -> date.plusWeeks(n)
                'm' -> date.plusMonths(n)
                'y','a' -> date.plusYears(n)
                else -> date.plusDays(n)
            }.toString()
        }
        interval.matchEntire(text)?.let {
            val minutes = (Duration.between(time(it.groupValues[1]), time(it.groupValues[2])).toMinutes() + 1440) % 1440
            return listOfNotNull(if (minutes >= 60) (minutes/60).toString()+" h" else null,
                if (minutes % 60 != 0L || minutes == 0L) (minutes%60).toString()+" min" else null).joinToString(" ")
        }
        clockMath.matchEntire(text)?.let {
            val (start, sign, delta) = it.destructured
            if (offset.replace(delta, "").isNotBlank()) return ""
            val seconds = offset.findAll(delta).sumOf { part ->
                part.groupValues[1].toLong() * when(part.groupValues[2].first()) {
                    'h' -> 3600L
                    'm' -> 60L
                    else -> 1L
                }
            }
            val end = today.atTime(time(start)).plusSeconds(if (sign == "-") -seconds else seconds)
            val days = end.toLocalDate().toEpochDay() - today.toEpochDay()
            val day = if (days == 0L) "" else if (days > 0) " (+$days d)" else " ($days d)"
            return end.toLocalTime().toString() + day
        }
        val parts = conversion.matchEntire(text) ?: return ""
        val (date, start, from, to) = parts.destructured
        if (start.all { it.isDigit() } && from.lowercase() in listOf("usd","brl","eur","gbp","cad","jpy")) return ""
        val sources = options(from, local)
        val targets = options(to, local)
        if (sources.isEmpty() || targets.isEmpty()) return ""
        val results = linkedSetOf<String>()
        // Prefer the leading interpretation on both sides, then vary one side at a time.
        val pairs = sources.flatMapIndexed { i, src -> targets.mapIndexed { j, dst ->
            Triple(i+j,src,dst)
        }}.sortedBy { it.first }
        for ((_, source, target) in pairs) {
            val src = source.zone
            val now = ZonedDateTime.now(clock.withZone(src))
            val original = if (start in listOf("now","agora")) listOf(now) else {
                val wall = (if (date == "") now.toLocalDate() else LocalDate.parse(date)).atTime(time(start))
                src.rules.getValidOffsets(wall).map { ZonedDateTime.ofLocal(wall, src, it) }
            }
            if (original.isEmpty() && results.isEmpty()) return "Time skipped by DST"
            for (instant in original) {
                val converted = instant.withZoneSameInstant(target.zone)
                val names = listOf(source.label,target.label).filter { it.isNotEmpty() }
                val labels = names.toMutableList()
                if (original.size > 1) labels.add("UTC" + instant.format(utcOffset))
                val suffix = if (labels.isEmpty()) "" else " · " + labels.joinToString(" → ")
                val hour = converted.format(times[if (twelveHour) 1 else 0]).lowercase()
                val shortDate = converted.format(dates[if (dayFirst) 1 else 0])
                results.add("(${converted.format(utcOffset)}) $hour $shortDate$suffix")
                if (results.size == 3) break
            }
            if (results.size == 3) break
        }
        return results.joinToString("\n")
    }
}
