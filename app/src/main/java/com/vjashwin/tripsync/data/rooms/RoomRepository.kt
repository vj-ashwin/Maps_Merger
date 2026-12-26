package com.vjashwin.tripsync.data.rooms

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.data.model.RecentTrip
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.data.model.UserProfile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

class RoomRepository(
    context: Context,
    private val database: FirebaseDatabase,
    val codes: RoomCodes,
) {

    private val prefs = context.getSharedPreferences("rooms", Context.MODE_PRIVATE)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /**
     * Firebase reads answer from its cache when offline, so they cannot show this. VALIDATED
     * also rules out Wi-Fi that has no internet behind it.
     */
    fun isOnline(): Boolean =
        connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    val online: Flow<Boolean> = flow {
        while (true) {
            emit(isOnline())
            delay(ONLINE_CHECK_MS)
        }
    }.distinctUntilChanged()

    /** The active trip on this phone. */
    fun savedCode(uid: String): String? = prefs.getString(uid, null)

    /** Closes the active trip without leaving it. */
    fun deactivate(uid: String) {
        prefs.edit().remove(uid).apply()
    }

    fun recents(uid: String): List<RecentTrip> {
        val stored = prefs.getString(recentKey(uid), null) ?: return emptyList()
        val array = JSONArray(stored)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            RecentTrip(item.getString("code"), item.getString("name"), item.getLong("lastOpened"))
        }
    }

    /** Makes this the active trip and puts it at the top of the recent list. */
    fun remember(uid: String, code: String, name: String) {
        val trip = RecentTrip(code, name, System.currentTimeMillis())
        val before = recents(uid)
        val after = RecentTrip.merge(listOf(trip), before)
        prefs.edit().putString(uid, code).apply()
        saveRecents(uid, after)

        // Not awaited: the phone's copy is enough until the write reaches the server.
        val remote = database.getReference("userRooms/$uid")
        remote.child(code).setValue(trip.toValue())
        before.filter { old -> after.none { it.code == old.code } }
            .forEach { remote.child(it.code).removeValue() }
    }

    fun removeRecent(uid: String, code: String) {
        if (savedCode(uid) == code) deactivate(uid)
        saveRecents(uid, recents(uid).filterNot { it.code == code })
        database.getReference("userRooms/$uid/$code").removeValue()
    }

    /** Merges the server's list into the phone's and drops trips that have ended. */
    suspend fun syncRecents(uid: String): List<RecentTrip> {
        val remote = withTimeout(TIMEOUT_MS) {
            database.getReference("userRooms/$uid").get().await()
        }.children.mapNotNull { it.toRecent() }

        val ended = RecentTrip.merge(recents(uid), remote).map { it.code }.filter { code ->
            try {
                !exists(code)
            } catch (e: TimeoutCancellationException) {
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
        ended.forEach { removeRecent(uid, it) }

        // Read the local list again: it may have changed while waiting.
        val merged = RecentTrip.merge(recents(uid), remote.filterNot { it.code in ended })
        saveRecents(uid, merged)
        return merged
    }

    /** False once the owner has ended the trip, or if the code never existed. */
    suspend fun exists(code: String): Boolean = withTimeout(TIMEOUT_MS) {
        database.getReference("joinCodes/$code").get().await().exists()
    }

    suspend fun create(roomName: String, owner: UserProfile): String = withTimeout(TIMEOUT_MS) {
        var code = codes.generate()
        while (exists(code)) code = codes.generate()

        database.reference.updateChildren(
            mapOf(
                "rooms/$code" to mapOf(
                    "name" to roomName,
                    "ownerUid" to owner.uid,
                    "status" to STATUS_ACTIVE,
                    "createdAt" to ServerValue.TIMESTAMP,
                    "members" to mapOf(owner.uid to memberValue(owner)),
                ),
                "joinCodes/$code" to mapOf("name" to roomName, "status" to STATUS_ACTIVE),
            ),
        ).await()
        remember(owner.uid, code, roomName)
        code
    }

    /** Also used to reopen a recent trip. Returns false when no active trip has this code. */
    suspend fun join(code: String, user: UserProfile): Boolean = withTimeout(TIMEOUT_MS) {
        // Non-members can read only this small node, not the room itself.
        val entry = database.getReference("joinCodes/$code").get().await()
        if (entry.child("status").getValue(String::class.java) != STATUS_ACTIVE) {
            return@withTimeout false
        }
        val member = database.getReference("rooms/$code/members/${user.uid}")
        val current = member.get().await()
        // Rejoining must not reset joinedAt.
        if (!current.exists()) {
            member.setValue(memberValue(user)).await()
        } else if (current.child("name").getValue(String::class.java) != user.name) {
            member.child("name").setValue(user.name).await()
        }
        remember(user.uid, code, entry.child("name").getValue(String::class.java).orEmpty())
        true
    }

    suspend fun updateMemberName(code: String, uid: String, name: String) {
        withTimeout(TIMEOUT_MS) {
            val member = database.getReference("rooms/$code/members/$uid")
            if (member.get().await().exists()) member.child("name").setValue(name).await()
        }
    }

    suspend fun leave(code: String, uid: String) {
        // A write only completes on server acknowledgement, so fail early when offline.
        if (exists(code)) {
            withTimeout(TIMEOUT_MS) {
                database.reference.updateChildren(
                    mapOf("rooms/$code/members/$uid" to null, "locations/$code/$uid" to null),
                ).await()
            }
        }
        removeRecent(uid, code)
    }

    /** Owner only: removes the room, its join code and all its locations together. */
    suspend fun endTrip(code: String, ownerUid: String) {
        if (exists(code)) {
            withTimeout(TIMEOUT_MS) {
                database.reference.updateChildren(
                    mapOf("rooms/$code" to null, "joinCodes/$code" to null, "locations/$code" to null),
                ).await()
            }
        }
        removeRecent(ownerUid, code)
    }

    /** The database rules let only the owner write it. */
    suspend fun setDestination(code: String, uid: String, place: Place) {
        withTimeout(TIMEOUT_MS) {
            database.getReference("rooms/$code/destination").setValue(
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

    suspend fun clearDestination(code: String) {
        withTimeout(TIMEOUT_MS) {
            database.getReference("rooms/$code/destination").removeValue().await()
        }
    }

    fun observeDestination(code: String): Flow<Destination?> = callbackFlow {
        val ref = database.getReference("rooms/$code/destination")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.toDestination())
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /** Emits null if the room is gone. Fails if the database refuses access. */
    fun observe(code: String): Flow<Room?> = callbackFlow {
        val ref = database.getReference("rooms/$code")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.toRoom(code))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /** One read from the server, for pull to refresh. */
    suspend fun fetch(code: String): Room? = withTimeout(TIMEOUT_MS) {
        database.getReference("rooms/$code").get().await().toRoom(code)
    }

    private fun DataSnapshot.toDestination(): Destination? {
        fun number(name: String) = child(name).value as? Number
        return Destination(
            lat = number("lat")?.toDouble() ?: return null,
            lng = number("lng")?.toDouble() ?: return null,
            name = child("name").getValue(String::class.java) ?: return null,
            setBy = child("setBy").getValue(String::class.java).orEmpty(),
            setAt = number("setAt")?.toLong() ?: 0L,
        )
    }

    private fun recentKey(uid: String) = "recent_$uid"

    private fun saveRecents(uid: String, trips: List<RecentTrip>) {
        val array = JSONArray()
        trips.forEach {
            array.put(JSONObject(it.toValue()).put("code", it.code))
        }
        prefs.edit().putString(recentKey(uid), array.toString()).apply()
    }

    private fun RecentTrip.toValue() = mapOf("name" to name, "lastOpened" to lastOpened)

    private fun DataSnapshot.toRecent(): RecentTrip? {
        return RecentTrip(
            code = key ?: return null,
            name = child("name").getValue(String::class.java) ?: return null,
            lastOpened = child("lastOpened").getValue(Long::class.java) ?: 0L,
        )
    }

    private fun memberValue(user: UserProfile) = mapOf(
        "name" to user.name,
        "color" to user.color,
        "joinedAt" to ServerValue.TIMESTAMP,
        "sharing" to false,
    )

    private fun DataSnapshot.toRoom(code: String): Room? {
        val ownerUid = child("ownerUid").getValue(String::class.java) ?: return null
        return Room(
            code = code,
            name = child("name").getValue(String::class.java).orEmpty(),
            ownerUid = ownerUid,
            members = child("members").children.mapNotNull { it.toMember() }.sortedBy { it.joinedAt },
            destination = child("destination").toDestination(),
        )
    }

    private fun DataSnapshot.toMember(): RoomMember? {
        return RoomMember(
            uid = key ?: return null,
            name = child("name").getValue(String::class.java) ?: return null,
            color = child("color").getValue(String::class.java) ?: return null,
            joinedAt = child("joinedAt").getValue(Long::class.java) ?: 0L,
            sharing = child("sharing").getValue(Boolean::class.java) == true,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val ONLINE_CHECK_MS = 3_000L
        const val STATUS_ACTIVE = "active"
    }
}
