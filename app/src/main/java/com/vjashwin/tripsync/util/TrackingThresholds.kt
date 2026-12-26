package com.vjashwin.tripsync.util

/** Location cost and battery limits, kept together so they can be tuned. */
object TrackingThresholds {
    const val REQUEST_INTERVAL_MS = 10_000L

    // Slightly under the request interval, so timing jitter does not skip every other fix.
    const val MOVING_WRITE_MS = 9_000L
    const val STILL_WRITE_MS = 60_000L
    const val MIN_MOVE_METRES = 10f

    /** Pins older than this are faded. */
    const val STALE_MS = 2 * 60_000L

    /** A member this close to the destination has arrived. */
    const val ARRIVED_METRES = 100.0

    /** A moved phone writes about every 10 s; a still one about every 60 s. */
    fun shouldWrite(elapsedMs: Long, movedMetres: Float): Boolean =
        elapsedMs >= STILL_WRITE_MS ||
            (elapsedMs >= MOVING_WRITE_MS && movedMetres >= MIN_MOVE_METRES)
}
