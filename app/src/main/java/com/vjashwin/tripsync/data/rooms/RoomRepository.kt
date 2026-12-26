package com.vjashwin.tripsync.data.rooms

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.data.snapshots
import com.vjashwin.tripsync.util.attempt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class RoomRepository(
    private val database: FirebaseDatabase,
    val codes: RoomCodes,
    val recents: RecentTripsStore,
) {
    /** False once the owner has ended the trip, or if the code never existed. */
    private suspend fun exists(code: String): Boolean = withTimeout(TIMEOUT_MS) {
        database.getReference("joinCodes/$code").get().await().exists()
    }

    /** True only when the server says so; an unreachable server does not count. */
    suspend fun isGone(code: String): Boolean =
        !attempt(TAG, "Checking a trip") { exists(code) }.getOrDefault(true)

    suspend fun syncRecents(uid: String) = recents.sync(uid, ::isGone)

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
        recents.remember(owner.uid, code, roomName)
        code
    }

    /** Returns false when no active trip has this code. */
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
        recents.remember(user.uid, code, entry.child("name").getValue(String::class.java).orEmpty())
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
        recents.remove(uid, code)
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
        recents.remove(ownerUid, code)
    }

    /** Emits null if the room is gone. Fails if the database refuses access. */
    fun observe(code: String): Flow<Room?> =
        database.getReference("rooms/$code").snapshots { it.toRoom(code) }

    /** One read from the server, for pull to refresh. */
    suspend fun fetch(code: String): Room? = withTimeout(TIMEOUT_MS) {
        database.getReference("rooms/$code").get().await().toRoom(code)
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
        const val TAG = "RoomRepository"
        const val TIMEOUT_MS = 15_000L
        const val STATUS_ACTIVE = "active"
    }
}
