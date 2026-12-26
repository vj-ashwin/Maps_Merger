package com.vjashwin.tripsync.data.location

/**
 * Keeps one write in flight. While it waits for signal, newer values replace each other, so a
 * reconnect sends only the latest position instead of every queued one. Main thread only.
 */
class LatestOnly<T : Any>(private val send: (value: T, done: () -> Unit) -> Unit) {
    private var busy = false
    private var closed = false
    private var pending: T? = null

    fun offer(value: T) {
        if (closed) return
        if (busy) {
            pending = value
            return
        }
        busy = true
        send(value) {
            busy = false
            val next = pending
            pending = null
            if (next != null) offer(next)
        }
    }

    fun close() {
        closed = true
        pending = null
    }
}
