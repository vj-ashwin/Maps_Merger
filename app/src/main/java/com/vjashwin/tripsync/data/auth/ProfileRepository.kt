package com.vjashwin.tripsync.data.auth

import com.google.firebase.database.FirebaseDatabase
import com.vjashwin.tripsync.data.model.AuthUser
import com.vjashwin.tripsync.data.model.MemberColors
import com.vjashwin.tripsync.data.model.UserProfile
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class ProfileRepository(private val database: FirebaseDatabase) {

    /** Creates or refreshes /users/{uid}, keeping the saved name and colour. */
    suspend fun saveProfile(user: AuthUser): UserProfile =
        // A write task only completes on server acknowledgement, so it never ends while offline.
        withTimeout(TIMEOUT_MS) {
            val ref = database.getReference("users").child(user.uid)
            val snapshot = ref.get().await()
            val stored = snapshot.child("color").getValue(String::class.java)
            val storedName = snapshot.child("name").getValue(String::class.java)
            val profile = UserProfile(
                uid = user.uid,
                // The Google name is only the default; the user may have changed it.
                name = storedName?.takeIf { it.isNotBlank() } ?: user.name,
                photoUrl = user.photoUrl,
                color = stored?.takeIf { it in MemberColors.palette } ?: MemberColors.forUid(user.uid),
            )
            ref.updateChildren(
                mapOf(
                    "name" to profile.name,
                    "photoUrl" to profile.photoUrl,
                    "color" to profile.color,
                ),
            ).await()
            profile
        }

    suspend fun rename(uid: String, name: String) {
        withTimeout(TIMEOUT_MS) {
            database.getReference("users/$uid/name").setValue(name).await()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
