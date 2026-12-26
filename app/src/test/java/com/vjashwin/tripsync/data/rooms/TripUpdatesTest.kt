package com.vjashwin.tripsync.data.rooms

import com.vjashwin.tripsync.data.model.Room
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TripUpdatesTest {
    private val room = Room("ABC234", "Goa", "me", emptyList())

    @Test
    fun losingAccessToAnEndedTripIsNotAConnectionProblem() = runBlocking {
        val refused = flow<Room?> {
            emit(room)
            throw IOException("permission denied")
        }
        assertEquals(
            listOf(TripUpdate.Loading, TripUpdate.Active(room), TripUpdate.Ended),
            tripUpdates(refused, 5_000) { true }.toList(),
        )
        assertEquals(
            listOf(TripUpdate.Loading, TripUpdate.Active(room), TripUpdate.Unavailable),
            tripUpdates(refused, 5_000) { false }.toList(),
        )
    }

    @Test
    fun aRemovedTripHasEnded() = runBlocking {
        val removed = flow<Room?> { emit(null) }
        assertEquals(
            listOf(TripUpdate.Loading, TripUpdate.Ended),
            tripUpdates(removed, 5_000) { false }.toList(),
        )
    }

    @Test
    fun aSlowTripStillArrivesAfterTheTimeout() = runBlocking {
        val slow = flow<Room?> {
            delay(300)
            emit(room)
        }
        assertEquals(
            listOf(TripUpdate.Loading, TripUpdate.Unavailable, TripUpdate.Active(room)),
            tripUpdates(slow, 20) { false }.toList(),
        )
    }
}
