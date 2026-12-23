package dev.quickbar.search

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.*

internal object Numbers {
    private val ptTerms = Regex("""\b(em|para|de|reais|quilos|horas|minutos|amanhã|hoje|dólar)\b""")
    fun portuguese(q:String):Boolean {
        if (ptTerms.containsMatchIn(q)) return true
        if (',' in q && '.' in q) return q.lastIndexOf(',') > q.lastIndexOf('.')
        if (',' in q && q.substringAfter(',').takeWhile(Char::isDigit).length != 3) return true
        return Locale.getDefault().language=="pt"
    }
    fun parse(raw:String, pt:Boolean):Double? {
        val comma = if (',' in raw && '.' in raw) raw.lastIndexOf(',') > raw.lastIndexOf('.') else pt
        val group = if (comma) '.' else ','
        val parts = raw.trimStart('+','-').substringBefore(if (comma) ',' else '.').split(group)
        val grouped = parts.size>1 && parts.first()!="0" && parts.first().length in 1..3 &&
            parts.drop(1).all { it.length==3 && it.all(Char::isDigit) }
        val number = if (grouped) raw.replace(group.toString(),"") else raw
        return number.replace(',','.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }
    fun format(value:Double, pt:Boolean, digits:Int=6, fixed:Boolean=false):String =
        NumberFormat.getNumberInstance(if(pt) Locale.forLanguageTag("pt-BR") else Locale.US).apply {
            maximumFractionDigits=digits
            minimumFractionDigits=if(fixed) digits else 0
            roundingMode=RoundingMode.HALF_UP
        }.format(value)
}

internal class Calculator {
    var previous = Double.NaN
    private var text = ""
    private var pos = 0
    private var localized = false
    private var percent = false
    private var divideByZero = false

    fun evaluate(query:String, pt:Boolean):String {
        if (query.length>128) return ""
        text=query.trim().lowercase().replace('×','*').replace('÷','/').replace('−','-')
            .replace(" of ","*").replace(" de ","*").replace("π","pi").replace("√","sqrt")
        pos=0
        localized=pt
        percent=false
        divideByZero=false
        val value=sum(0)
        if(peek()!=null) return ""
        return when {
            divideByZero -> "Cannot divide by zero"
            value.isNaN() -> ""
            !value.isFinite() || abs(value)>9007199254740991.0 -> "Number out of range"
            abs(value)<1e-14 -> "0"
            abs(value)<1e-9 -> value.toString()
            else -> BigDecimal.valueOf(value).setScale(10,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
    }

    private fun peek():Char? {
        while(text.getOrNull(pos)==' ') pos++
        return text.getOrNull(pos)
    }
    private fun eat(c:Char):Boolean {
        if(peek()!=c) return false
        pos++
        return true
    }
    private fun sum(depth:Int):Double {
        var n=product(depth)
        while(true) {
            val sign=when { eat('+')->1; eat('-')->-1; else->return n }
            val rhs=product(depth)
            n+=sign*rhs*(if(percent) n else 1.0)
            percent=false
        }
    }
    private fun product(depth:Int):Double {
        var n=power(depth)
        while(true) {
            val divide=when { eat('*')->false; eat('/')->true; else->return n }
            val rhs=power(depth)
            if(divide && rhs==0.0) divideByZero=true
            n=if(divide) n/rhs else n*rhs
            percent=false
        }
    }
    private fun power(depth:Int):Double {
        if(depth>24) return Double.NaN
        if(eat('-')) return -power(depth+1)
        if(eat('+')) return power(depth+1)
        var n=atom(depth)
        if(eat('^')) n=n.pow(power(depth+1))
        percent=eat('%')
        return if(percent) n/100 else n
    }
    private fun atom(depth:Int):Double {
        val start=pos
        while(pos<text.length && text[pos] in 'a'..'z') pos++
        val name=text.substring(start,pos)
        when(name) { "pi"->return PI; "e"->return E; "ans","anterior"->return previous }
        if(eat('(')) {
            val x=sum(depth+1)
            val v=if(eat('°')) Math.toRadians(x) else x
            if(!eat(')')) return Double.NaN
            return when(name) {
                ""->v; "sqrt","raiz"->sqrt(v); "sin","sen"->sin(v); "cos"->cos(v)
                "tan"->tan(v); "abs"->abs(v); "log"->log10(v); "ln"->ln(v)
                else->Double.NaN
            }
        }
        if(name.isNotEmpty()) return Double.NaN
        while(pos<text.length && text[pos] in "0123456789.,") pos++
        val n=Numbers.parse(text.substring(start,pos),localized) ?: return Double.NaN
        if(text.getOrNull(pos)!='e') return n
        val exponent=++pos
        if(text.getOrNull(pos)=='+' || text.getOrNull(pos)=='-') pos++
        while(pos<text.length && text[pos].isDigit()) pos++
        return n*10.0.pow(text.substring(exponent,pos).toIntOrNull() ?: return Double.NaN)
    }
}
