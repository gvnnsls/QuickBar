package dev.quickbar.search

internal object IdleReset {
    fun remaining(seconds:Int, elapsed:Long):Long? =
        if(seconds<=0) null else (seconds*1000L-elapsed).coerceAtLeast(0L)
}
