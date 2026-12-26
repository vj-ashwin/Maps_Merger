package com.vjashwin.tripsync.data.location

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.vjashwin.tripsync.data.model.MemberLocation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Writes are not awaited: offline persistence sends them when the signal returns. */
class LocationRepository(private val database: FirebaseDatabase) {

    private var sender: LatestOnly<MemberLocation>? = null

    fun write(location: MemberLocation) {
        sender?.offer(location)
    }

    private fun send(code: String, uid: String, location: MemberLocation, done: () -> Unit) {
        database.getReference("locations/$code/$uid")
            .setValue(
                mapOf(
                    "lat" to location.lat,
                    "lng" to location.lng,
                    "accuracy" to location.accuracy,
                    "speed" to location.speed,
                    "bearing" to location.bearing,
                    "battery" to location.battery,
                    "ts" to location.ts,
                ),
            )
            .addOnCompleteListener { task ->
                task.exception?.let {
                    Log.w(TAG, "Location write refused: ${it.javaClass.simpleName}")
                }
                done()
            }
    }

    fun startSharing(code: String, uid: String) {
        sender?.close()
        sender = LatestOnly { location, done -> send(code, uid, location, done) }
        keepCached(code, true)
        sharingFlag(code, uid).setValue(true)
    }

    /** Also removes the last position: it is visible only while sharing is on. */
    fun stopSharing(code: String, uid: String) {
        sender?.close()
        sender = null
        keepCached(code, false)
        sharingFlag(code, uid).setValue(false)
        database.getReference("locations/$code/$uid").removeValue()
    }

    /** Keeps the trip and friends' last positions on the phone for when the signal drops. */
    fun keepCached(code: String, keep: Boolean) {
        database.getReference("rooms/$code").keepSynced(keep)
        database.getReference("locations/$code").keepSynced(keep)
    }

    fun observe(code: String): Flow<Map<String, MemberLocation>> =
        database.getReference("locations/$code").snapshots { snapshot ->
            snapshot.children.mapNotNull { child ->
                val uid = child.key ?: return@mapNotNull null
                child.toLocation()?.let { uid to it }
            }.toMap()
        }

    /** False once this user has left or the trip has ended. */
    fun observeMembership(code: String, uid: String): Flow<Boolean> =
        database.getReference("rooms/$code/members/$uid").snapshots { it.hasChild("joinedAt") }

    private fun sharingFlag(code: String, uid: String) =
        database.getReference("rooms/$code/members/$uid/sharing")

    private fun <T> DatabaseReference.snapshots(map: (DataSnapshot) -> T): Flow<T> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(map(snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        addValueEventListener(listener)
        awaitClose { removeEventListener(listener) }
    }

    private fun DataSnapshot.toLocation(): MemberLocation? {
        fun number(name: String) = child(name).value as? Number
        return MemberLocation(
            lat = number("lat")?.toDouble() ?: return null,
            lng = number("lng")?.toDouble() ?: return null,
            accuracy = number("accuracy")?.toFloat() ?: 0f,
            speed = number("speed")?.toFloat() ?: 0f,
            bearing = number("bearing")?.toFloat() ?: 0f,
            battery = number("battery")?.toInt() ?: 0,
            ts = number("ts")?.toLong() ?: return null,
        )
    }

    private companion object {
        const val TAG = "LocationRepository"
    }
}
