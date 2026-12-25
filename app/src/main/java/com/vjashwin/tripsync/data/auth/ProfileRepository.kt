package com.vjashwin.tripsync.data.auth

import com.google.firebase.database.FirebaseDatabase
import com.vjashwin.tripsync.data.model.AuthUser
import com.vjashwin.tripsync.data.model.MemberColors
import com.vjashwin.tripsync.data.model.UserProfile
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class ProfileRepository(private val database: FirebaseDatabase) {

    /** Creates or refreshes /users/{uid}, keeping a colour that was already assigned. */
    suspend fun saveProfile(user: AuthUser): UserProfile =
        // A write task only completes on server acknowledgement, so it never ends while offline.
        withTimeout(TIMEOUT_MS) {
            val ref = database.getReference("users").child(user.uid)
            val stored = ref.child("color").get().await().getValue(String::class.java)
            val profile = UserProfile(
                uid = user.uid,
                name = user.name,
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

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
