package com.cliboard.app.core

/**
 * Injectable wall-clock abstraction for deterministic 24-hour TTL testing.
 */
fun interface Clock {
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
