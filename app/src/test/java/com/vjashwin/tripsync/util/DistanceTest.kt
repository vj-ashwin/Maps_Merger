package com.vjashwin.tripsync.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceTest {
    @Test
    fun distancesAreStraightLineMetres() {
        assertEquals(0.0, distanceMetres(13.0, 80.0, 13.0, 80.0), 0.001)
        // One thousandth of a degree of latitude is about 111 m.
        assertEquals(111.2, distanceMetres(13.0, 80.0, 13.001, 80.0), 1.0)
        assertTrue(distanceMetres(13.0, 80.0, 13.0008, 80.0) < TrackingThresholds.ARRIVED_METRES)
    }
}
