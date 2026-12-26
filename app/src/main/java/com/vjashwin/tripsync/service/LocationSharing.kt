package com.vjashwin.tripsync.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.vjashwin.tripsync.data.location.LocationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SharingSession(val code: String, val uid: String)

/** Turns sharing on and off. Only one trip can be shared with at a time. */
class LocationSharing(
    private val context: Context,
    private val locations: LocationRepository,
) {
    private val prefs = context.getSharedPreferences("sharing", Context.MODE_PRIVATE)

    private val _code = MutableStateFlow<String?>(null)

    /** The trip the service is currently sharing with. */
    val code: StateFlow<String?> = _code.asStateFlow()

    /** Survives the process being killed, so a restarted service can carry on. */
    fun session(): SharingSession? {
        val code = prefs.getString(KEY_CODE, null) ?: return null
        val uid = prefs.getString(KEY_UID, null) ?: return null
        return SharingSession(code, uid)
    }

    /** Call only while the app is on screen and location permission is granted. */
    fun start(code: String, uid: String): Boolean {
        stopUnless(code)
        prefs.edit().putString(KEY_CODE, code).putString(KEY_UID, uid).apply()
        return try {
            ContextCompat.startForegroundService(context, serviceIntent())
            true
        } catch (e: Exception) {
            Log.w(TAG, "Could not start sharing: ${e.javaClass.simpleName}")
            clear()
            false
        }
    }

    fun stop() {
        session()?.let { locations.stopSharing(it.code, it.uid) }
        clear()
    }

    fun stopIf(code: String) {
        if (session()?.code == code) stop()
    }

    fun stopUnless(code: String) {
        if (session()?.code != code) stop()
    }

    /** Stops without touching the database, for when access is already gone. */
    fun clear() {
        prefs.edit().clear().apply()
        _code.value = null
        context.stopService(serviceIntent())
    }

    fun onServiceRunning(code: String) {
        _code.value = code
    }

    fun onServiceStopped() {
        _code.value = null
    }

    private fun serviceIntent() = Intent(context, LocationForegroundService::class.java)

    private companion object {
        const val TAG = "LocationSharing"
        const val KEY_CODE = "code"
        const val KEY_UID = "uid"
    }
}
