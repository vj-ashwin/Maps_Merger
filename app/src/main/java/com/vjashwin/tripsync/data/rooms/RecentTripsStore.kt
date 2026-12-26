package com.vjashwin.tripsync.data.rooms

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import com.vjashwin.tripsync.data.model.RecentTrip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/** The user's trips, kept on the phone and in /userRooms. Main thread only. */
class RecentTripsStore(context: Context, private val database: FirebaseDatabase) {

    private val prefs = context.getSharedPreferences("rooms", Context.MODE_PRIVATE)
    private val lists = mutableMapOf<String, MutableStateFlow<List<RecentTrip>>>()

    fun observe(uid: String): StateFlow<List<RecentTrip>> = list(uid).asStateFlow()

    fun nameOf(uid: String, code: String): String =
        list(uid).value.firstOrNull { it.code == code }?.name?.ifBlank { null } ?: code

    /** The trip opened last on this phone. */
    fun lastCode(uid: String): String? = prefs.getString(uid, null)

    /** Puts this trip at the top of the list. */
    fun remember(uid: String, code: String, name: String) {
        val trip = RecentTrip(code, name, System.currentTimeMillis())
        val before = list(uid).value
        val after = RecentTrip.merge(listOf(trip), before)
        prefs.edit().putString(uid, code).apply()
        save(uid, after)

        // Not awaited: the phone's copy is enough until the write reaches the server.
        val remote = database.getReference("userRooms/$uid")
        remote.child(code).setValue(trip.toValue())
        before.filter { old -> after.none { it.code == old.code } }
            .forEach { remote.child(it.code).removeValue() }
    }

    fun remove(uid: String, code: String) {
        if (lastCode(uid) == code) prefs.edit().remove(uid).apply()
        save(uid, list(uid).value.filterNot { it.code == code })
        database.getReference("userRooms/$uid/$code").removeValue()
    }

    /** Merges the server's list into the phone's and drops the trips that are [gone]. */
    suspend fun sync(uid: String, gone: suspend (code: String) -> Boolean) {
        val remote = withTimeout(TIMEOUT_MS) {
            database.getReference("userRooms/$uid").get().await()
        }.children.mapNotNull { it.toRecent() }

        val ended = RecentTrip.merge(list(uid).value, remote).map { it.code }.filter { gone(it) }
        ended.forEach { remove(uid, it) }

        // Read the phone's list again: it may have changed while waiting.
        save(uid, RecentTrip.merge(list(uid).value, remote.filterNot { it.code in ended }))
    }

    private fun list(uid: String) = lists.getOrPut(uid) { MutableStateFlow(load(uid)) }

    private fun load(uid: String): List<RecentTrip> {
        val array = JSONArray(prefs.getString(key(uid), null) ?: return emptyList())
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            RecentTrip(item.getString("code"), item.getString("name"), item.getLong("lastOpened"))
        }
    }

    private fun save(uid: String, trips: List<RecentTrip>) {
        list(uid).value = trips
        val array = JSONArray()
        trips.forEach { array.put(JSONObject(it.toValue()).put("code", it.code)) }
        prefs.edit().putString(key(uid), array.toString()).apply()
    }

    private fun key(uid: String) = "recent_$uid"

    private fun RecentTrip.toValue() = mapOf("name" to name, "lastOpened" to lastOpened)

    private fun DataSnapshot.toRecent(): RecentTrip? {
        return RecentTrip(
            code = key ?: return null,
            name = child("name").getValue(String::class.java) ?: return null,
            lastOpened = child("lastOpened").getValue(Long::class.java) ?: 0L,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
