package com.vjashwin.tripsync.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.data.model.MemberColors
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.ui.components.readableOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapTripTest {
    private val now = 10_000_000L
    private val room = Room(
        code = "ABC234",
        name = "Goa",
        ownerUid = "me",
        members = listOf("me", "far", "near", "off").map {
            RoomMember(it, it, "#D32F2F", 0, sharing = it != "off")
        },
        destination = Destination(15.0, 73.0, "Beach", "me", 0),
    )

    private fun at(lat: Double, battery: Int = 50, minutes: Int = 0) =
        MemberLocation(lat, 73.0, 5f, 0f, 0f, battery, now - minutes * 60_000L)

    @Test
    fun membersAreSortedByDistanceWithUnknownPositionsLast() {
        val locations = mapOf(
            "far" to at(16.0, battery = 0, minutes = 90),
            "near" to at(15.0005, battery = 12, minutes = 3),
        )
        val trip = mapTrip(room, locations, "me", GeoPoint(15.1, 73.0), now)

        assertEquals(listOf("near", "far", "me", "off"), trip.members.map { it.uid })
        val (near, far, me) = trip.members
        assertTrue(near.arrived && near.stale)
        assertEquals(12, near.battery)
        assertNull(far.battery)
        assertEquals(90, far.minutesAgo)
        assertNull(me.metresFromMe)
        assertEquals(3, trip.newestMinutes)
        // Measured from this phone's own fix, because it is not sharing.
        assertEquals(11_120.0, trip.metresToGo!!, 50.0)
        assertTrue(trip.isOwner)
    }

    @Test
    fun aClockAheadOfThisPhoneIsNotInTheFuture() {
        val trip = mapTrip(room, mapOf("near" to at(15.0, minutes = -5)), "me", null, now)
        assertEquals(0, trip.members.first().minutesAgo)
        assertNull(trip.metresToGo)
    }

    @Test
    fun addressesStartWithTheirUsefulPart() {
        val lake = Place("Ooty Lake, Ooty, Tamil Nadu", 0.0, 0.0)
        assertEquals("Ooty Lake", lake.title)
        assertEquals("Ooty, Tamil Nadu", lake.address)
        assertEquals("12, MG Road", Place("12, MG Road, Bengaluru", 0.0, 0.0).title)
        assertEquals("", Place("Dropped pin", 0.0, 0.0).address)
        assertEquals("42", Place("42", 0.0, 0.0).title)
    }

    @Test
    fun initialsAreReadableOnEveryMemberColour() {
        MemberColors.palette.forEach { hex ->
            val background = Color(0xFF000000 or hex.drop(1).toLong(16))
            val levels = listOf(background, readableOn(background)).map { it.luminance() + 0.05f }
            assertTrue(hex, levels.max() / levels.min() >= 4.5f)
        }
    }
}
