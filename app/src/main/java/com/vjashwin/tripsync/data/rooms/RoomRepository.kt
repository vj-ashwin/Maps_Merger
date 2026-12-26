package com.vjashwin.tripsync.data.rooms

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.data.model.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class RoomRepository(context: Context, private val database: FirebaseDatabase) {

    // The room this phone is in. Kept locally so the database layout stays as planned.
    private val prefs = context.getSharedPreferences("rooms", Context.MODE_PRIVATE)

    fun savedCode(uid: String): String? = prefs.getString(uid, null)

    fun forget(uid: String) {
        prefs.edit().remove(uid).apply()
    }

    private fun remember(uid: String, code: String) {
        prefs.edit().putString(uid, code).apply()
    }

    /** False once the owner has ended the trip, or if the code never existed. */
    suspend fun exists(code: String): Boolean = withTimeout(TIMEOUT_MS) {
        database.getReference("joinCodes/$code").get().await().exists()
    }

    suspend fun create(roomName: String, owner: UserProfile): String = withTimeout(TIMEOUT_MS) {
        var code = RoomCodes.generate()
        while (exists(code)) code = RoomCodes.generate()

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
        remember(owner.uid, code)
        code
    }

    /** Returns false when there is no active trip with this code. */
    suspend fun join(code: String, user: UserProfile): Boolean = withTimeout(TIMEOUT_MS) {
        // Non-members can read only this small node, not the room itself.
        val entry = database.getReference("joinCodes/$code").get().await()
        if (entry.child("status").getValue(String::class.java) != STATUS_ACTIVE) {
            return@withTimeout false
        }
        val member = database.getReference("rooms/$code/members/${user.uid}")
        // Rejoining must not reset joinedAt.
        if (!member.get().await().exists()) member.setValue(memberValue(user)).await()
        remember(user.uid, code)
        true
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
        forget(uid)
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
        forget(ownerUid)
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
        )
    }

    private fun DataSnapshot.toMember(): RoomMember? {
        return RoomMember(
            uid = key ?: return null,
            name = child("name").getValue(String::class.java) ?: return null,
            color = child("color").getValue(String::class.java) ?: return null,
            joinedAt = child("joinedAt").getValue(Long::class.java) ?: 0L,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val STATUS_ACTIVE = "active"
    }
}
