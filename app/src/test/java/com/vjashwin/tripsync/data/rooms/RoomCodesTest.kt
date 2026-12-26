package com.vjashwin.tripsync.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomCodesTest {
    @Test
    fun generatedCodesUseOnlyUnambiguousCharacters() {
        repeat(200) {
            val code = RoomCodes.generate()
            assertEquals(RoomCodes.LENGTH, code.length)
            assertTrue(code.all { it in RoomCodes.ALPHABET && it !in "0O1I" })
        }
    }

    @Test
    fun typedInputIsUppercasedAndCleaned() {
        assertEquals("ABC234", RoomCodes.normalise(" abc-o1 2345 "))
    }
}
