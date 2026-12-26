package com.vjashwin.tripsync.data.rooms

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.data.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** The database rules let only the owner write it. */
class DestinationRepository(private val database: FirebaseDatabase) {

    suspend fun set(code: String, uid: String, place: Place) {
        withTimeout(TIMEOUT_MS) {
            node(code).setValue(
                mapOf(
                    "lat" to place.lat,
                    "lng" to place.lng,
                    "name" to place.name,
                    "setBy" to uid,
                    "setAt" to ServerValue.TIMESTAMP,
                ),
            ).await()
        }
    }

    suspend fun clear(code: String) {
        withTimeout(TIMEOUT_MS) { node(code).removeValue().await() }
    }

    fun observe(code: String): Flow<Destination?> = node(code).snapshots { it.toDestination() }

    private fun node(code: String) = database.getReference("rooms/$code/destination")

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}

internal fun DataSnapshot.toDestination(): Destination? {
    fun number(name: String) = child(name).value as? Number
    return Destination(
        lat = number("lat")?.toDouble() ?: return null,
        lng = number("lng")?.toDouble() ?: return null,
        name = child("name").getValue(String::class.java) ?: return null,
        setBy = child("setBy").getValue(String::class.java).orEmpty(),
        setAt = number("setAt")?.toLong() ?: 0L,
    )
}
