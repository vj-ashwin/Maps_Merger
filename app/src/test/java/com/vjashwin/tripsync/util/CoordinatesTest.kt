package com.vjashwin.tripsync.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinatesTest {
    @Test
    fun readsCopiedCoordinates() {
        assertEquals(11.41020 to 76.69500, parseCoordinates("11.41020, 76.69500"))
        assertEquals(-33.5 to -70.25, parseCoordinates(" (-33.5,-70.25)\n"))
    }

    @Test
    fun rejectsOtherText() {
        assertNull(parseCoordinates(""))
        assertNull(parseCoordinates("Ooty Lake"))
        assertNull(parseCoordinates("11, 76"))
        assertNull(parseCoordinates("91.0, 76.0"))
        assertNull(parseCoordinates("at 11.4, 76.6 today"))
    }
}
