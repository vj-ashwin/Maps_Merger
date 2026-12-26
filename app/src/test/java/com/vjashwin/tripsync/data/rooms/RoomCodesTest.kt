package com.vjashwin.tripsync.data.rooms

import com.vjashwin.tripsync.data.model.RecentTrip
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomCodesTest {
    private val words = File("src/main/res/raw/room_words.txt").readLines()
    private val codes = RoomCodes(words)

    @Test
    fun generatedCodesAreAcceptedAndMatchTheDatabaseRules() {
        assertEquals(2048, words.toSet().size)
        val rule = Regex("^[A-Z]{3,8}-[A-Z]{3,8}-[A-Z]{3,8}$")
        repeat(200) {
            val code = codes.generate()
            assertEquals(code, codes.parse(code))
            assert(rule.matches(code))
        }
    }

    @Test
    fun onlyACompleteCodeIsAccepted() {
        assertEquals("ABC234", codes.parse("  abc234 "))
        assertEquals("ABANDON-ABILITY-ABLE", codes.parse("abandon ability able"))
        assertNull(codes.parse("ABC2345"))
        assertNull(codes.parse("abc-234"))
        assertNull(codes.parse("abandon-ability"))
        assertNull(codes.parse("Join my trip ABC234"))
    }

    @Test
    fun recentTripsKeepTheNewestFivePerCode() {
        val old = (1..6).map { RecentTrip("C$it", "Trip", it.toLong()) }
        val merged = RecentTrip.merge(old, listOf(RecentTrip("C1", "Trip", 10)))
        assertEquals(listOf("C1", "C6", "C5", "C4", "C3"), merged.map { it.code })
    }
}
