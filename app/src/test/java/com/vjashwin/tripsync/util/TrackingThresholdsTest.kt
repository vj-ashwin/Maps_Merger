package com.vjashwin.tripsync.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingThresholdsTest {
    @Test
    fun movingWritesEveryTenSecondsAndStillEveryMinute() {
        assertTrue(TrackingThresholds.shouldWrite(10_000, 25f))
        assertFalse(TrackingThresholds.shouldWrite(5_000, 25f))
        assertFalse(TrackingThresholds.shouldWrite(30_000, 3f))
        assertTrue(TrackingThresholds.shouldWrite(60_000, 0f))
    }
}
