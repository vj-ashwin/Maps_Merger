package com.vjashwin.tripsync.data.rooms

import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.util.attempt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

private const val LOAD_TIMEOUT_MS = 15_000L

sealed interface TripUpdate {
    data object Loading : TripUpdate

    /** Could not be read. It may still arrive when the signal returns. */
    data object Unavailable : TripUpdate

    /** The owner ended it, so trying again cannot help. */
    data object Ended : TripUpdate
    data class Active(val room: Room) : TripUpdate
}

/** Follows one trip and tells an ended trip apart from a connection problem. */
fun RoomRepository.follow(code: String): Flow<TripUpdate> =
    tripUpdates(observe(code), LOAD_TIMEOUT_MS) { isGone(code) }

internal fun tripUpdates(
    rooms: Flow<Room?>,
    timeoutMs: Long,
    isGone: suspend () -> Boolean,
): Flow<TripUpdate> = channelFlow {
    send(TripUpdate.Loading)
    // The listener stays silent while offline with nothing cached.
    val timeout = launch {
        delay(timeoutMs)
        send(TripUpdate.Unavailable)
    }
    val result = attempt("TripUpdates", "Reading a trip") {
        rooms.collect { room ->
            timeout.cancel()
            send(if (room == null) TripUpdate.Ended else TripUpdate.Active(room))
        }
    }
    timeout.cancel()
    // Members lose read access the moment the owner ends the trip.
    if (result.isFailure) send(if (isGone()) TripUpdate.Ended else TripUpdate.Unavailable)
}
