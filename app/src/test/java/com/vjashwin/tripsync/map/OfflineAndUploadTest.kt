package com.vjashwin.tripsync.map

import com.vjashwin.tripsync.data.location.LatestOnly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAndUploadTest {
    @Test
    fun smallAreasFitTheTileLimitAndLargeOnesDoNot() {
        val town = MapArea(north = 11.45, east = 76.75, south = 11.35, west = 76.65)
        val country = MapArea(north = 30.0, east = 85.0, south = 10.0, west = 70.0)
        assertTrue(town.tileCount(14) < 100)
        assertTrue(country.tileCount(14) > 3_000)
    }

    @Test
    fun onlyTheLatestValueIsSentAfterAWait() {
        val sent = mutableListOf<Int>()
        var done: () -> Unit = {}
        val latest = LatestOnly<Int> { value, finished ->
            sent += value
            done = finished
        }
        (1..5).forEach(latest::offer)
        done()
        assertEquals(listOf(1, 5), sent)
        latest.offer(6)
        latest.close()
        done()
        assertEquals(listOf(1, 5), sent)
    }
}
