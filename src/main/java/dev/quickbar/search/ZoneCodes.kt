package dev.quickbar.search

import java.time.ZoneId
import java.time.ZoneOffset

internal object ZoneCodes {
    data class Choice(val zone: ZoneId, val label: String = "")
    private fun choices(vararg rows: Pair<String,String>) =
        rows.map { (name,offset) -> Choice(ZoneOffset.of(offset), name) }

    // First meaning is the default. Distinguish alternate regional uses by label.
    private val ambiguous = mapOf(
        "cst" to choices("US Central" to "-06","China" to "+08","Cuba" to "-05"),
        "ist" to choices("India" to "+05:30","Ireland" to "+01","Israel" to "+02"),
        "bst" to choices("Britain" to "+01","Bangladesh" to "+06","Bougainville" to "+11"),
        "ast" to choices("Atlantic" to "-04","Arabia" to "+03"),
        "amt" to choices("Amazon" to "-04","Armenia" to "+04"),
        "gst" to choices("Gulf" to "+04","S. Georgia" to "-02"),
        "cdt" to choices("US Central" to "-05","Cuba" to "-04"),
        "adt" to choices("Atlantic" to "-03","Arabia" to "+04"),
        "sst" to choices("Samoa" to "-11","Singapore" to "+08"),
        "mst" to choices("Mountain" to "-07","Malaysia" to "+08"),
        "pst" to choices("Pacific" to "-08","Philippines" to "+08")
    )
    // Supplement Java's regional display names, which often use numeric UTC offsets.
    private val fixed = buildMap<String, ZoneId> {
        fun add(offset: String, codes: String) {
            for (code in codes.split(" ")) put(code, ZoneOffset.of(offset))
        }
        add("-12","aoe idlw y")
        add("-11","nut x")
        add("-10","hst hast taht ckt w")
        add("-09:30","mart")
        add("-09","akst hadt gamt gitt v")
        add("-08","akdt pit u")
        add("-07","pdt t")
        add("-06","mdt galt east s")
        add("-05","est cot pet ect act easst r")
        add("-04","edt bot clt fkt gyt pyt vet q")
        add("-03:30","nst")
        add("-03","brt art clst fkst gft pyst srt uyt p")
        add("-02:30","ndt")
        add("-02","brst fnt uyst o")
        add("-01","azot cvt egt n")
        add("Z","gmt utc ut z wet azost egst")
        add("+01","cet west wat met a")
        add("+02","cest eet cat sast mest b")
        add("+03","eest msk eat trt fet idt c")
        add("+03:30","irst")
        add("+04","azt get mut ret sct samt d")
        add("+04:30","aft irdt")
        add("+05","pkt mvt tft tjt tmt uzt yekt e")
        add("+05:30","slst")
        add("+05:45","npt")
        add("+06","bdt btt iot kgt omst f")
        add("+06:30","mmt cct")
        add("+07","ict wib krat hovt g")
        add("+08","awst hkt sgt myt pht phst wita irkt ulat h")
        add("+08:45","acwst")
        add("+09","jst kst wit tlt pwt yakt i")
        add("+09:30","acst")
        add("+10","aest chst pgt vlat k")
        add("+10:30","acdt lhst")
        add("+11","aedt lhdt magt nct sbt vut sakt nft l")
        add("+12","nzst fjt gilt mht pett tvt wakt m")
        add("+12:45","chast")
        add("+13","nzdt tkt tot phot wst")
        add("+13:45","chadt")
        add("+14","lint")
        put("pt",ZoneId.of("America/Los_Angeles"))
        put("mt",ZoneId.of("America/Denver"))
        put("ct",ZoneId.of("America/Chicago"))
        put("et",ZoneId.of("America/New_York"))
    }

    fun lookup(key: String): List<Choice>? =
        ambiguous[key] ?: fixed[key]?.let { listOf(Choice(it)) }
}
