package com.vjashwin.tripsync.data.auth

import android.content.Context
import com.google.firebase.database.FirebaseDatabase
import com.vjashwin.tripsync.data.model.AuthUser
import com.vjashwin.tripsync.data.model.MemberColors
import com.vjashwin.tripsync.data.model.UserProfile
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class ProfileRepository(context: Context, private val database: FirebaseDatabase) {

    private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    /** The profile last used on this phone, so the app also opens without internet. */
    fun cached(uid: String): UserProfile? {
        if (prefs.getString(KEY_UID, null) != uid) return null
        return UserProfile(
            uid = uid,
            name = prefs.getString(KEY_NAME, null) ?: return null,
            photoUrl = prefs.getString(KEY_PHOTO, null),
            color = prefs.getString(KEY_COLOR, null) ?: return null,
        )
    }

    fun cache(profile: UserProfile) {
        prefs.edit()
            .putString(KEY_UID, profile.uid)
            .putString(KEY_NAME, profile.name)
            .putString(KEY_PHOTO, profile.photoUrl)
            .putString(KEY_COLOR, profile.color)
            .apply()
    }

    fun clearCache() {
        prefs.edit().clear().apply()
    }

    /** Creates or refreshes /users/{uid}, keeping the saved name and colour. */
    suspend fun saveProfile(user: AuthUser): UserProfile =
        // A write task only completes on server acknowledgement, so it never ends while offline.
        withTimeout(TIMEOUT_MS) {
            val ref = database.getReference("users").child(user.uid)
            val snapshot = ref.get().await()
            fun stored(key: String) = snapshot.child(key).getValue(String::class.java)
            val profile = UserProfile(
                uid = user.uid,
                // The Google name is only the default; the user may have changed it.
                name = stored("name")?.takeIf { it.isNotBlank() } ?: user.name,
                photoUrl = user.photoUrl,
                color = stored("color")?.takeIf { it in MemberColors.palette }
                    ?: MemberColors.forUid(user.uid),
            )
            // Only what differs: a write queued while offline must not undo a later rename.
            val changes = mapOf(
                "name" to profile.name,
                "photoUrl" to profile.photoUrl,
                "color" to profile.color,
            ).filter { (key, value) -> stored(key) != value }
            if (changes.isNotEmpty()) ref.updateChildren(changes).await()
            profile
        }

    suspend fun rename(uid: String, name: String) {
        withTimeout(TIMEOUT_MS) {
            database.getReference("users/$uid/name").setValue(name).await()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        const val KEY_UID = "uid"
        const val KEY_NAME = "name"
        const val KEY_PHOTO = "photoUrl"
        const val KEY_COLOR = "color"
    }
}
