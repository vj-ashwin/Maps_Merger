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

    private val _state = MutableStateFlow<SharingState>(SharingState.Off)
    val state: StateFlow<SharingState> = _state.asStateFlow()

    /** Survives the process being killed, so a restarted service can carry on. */
    fun session(): SharingSession? {
        val code = prefs.getString(KEY_CODE, null) ?: return null
        val uid = prefs.getString(KEY_UID, null) ?: return null
        return SharingSession(code, uid)
    }

    /**
     * Call only while the app is on screen and location permission is granted. The result arrives
     * in [state], because the service can still fail after Android accepts the request.
     */
    fun start(code: String, uid: String) {
        if (session()?.code != code) stop()
        prefs.edit().putString(KEY_CODE, code).putString(KEY_UID, uid).apply()
        _state.value = SharingState.Starting(code)
        try {
            ContextCompat.startForegroundService(context, serviceIntent())
        } catch (e: Exception) {
            Log.w(TAG, "Could not start sharing: ${e.javaClass.simpleName}")
            fail()
        }
    }

    /**
     * Carries on after a force stop or an app update, which end the service without restarting
     * it. Until then friends see an old position marked as shared. Call while on screen.
     */
    fun resume() {
        val session = session() ?: return
        if (_state.value == SharingState.Off) start(session.code, session.uid)
    }

    fun stop() {
        session()?.let { locations.stopSharing(it.code, it.uid) }
        clear()
    }

    fun stopIf(code: String) {
        if (session()?.code == code) stop()
    }

    /** Stops without touching the database, for when access is already gone. */
    fun clear() {
        prefs.edit().clear().apply()
        _state.value = SharingState.Off
        context.stopService(serviceIntent())
    }

    fun clearIf(code: String) {
        if (session()?.code == code) clear()
    }

    /** Stops and leaves a failure for the screen to show. */
    fun fail() {
        val code = session()?.code
        // Friends must not keep seeing an old position marked as shared.
        stop()
        if (code != null) _state.value = SharingState.Failed(code)
    }

    fun onServiceRunning(code: String) {
        _state.value = SharingState.On(code)
    }

    fun onServiceStopped() {
        _state.value = _state.value.afterServiceStopped()
    }

    private fun serviceIntent() = Intent(context, LocationForegroundService::class.java)

    private companion object {
        const val TAG = "LocationSharing"
        const val KEY_CODE = "code"
        const val KEY_UID = "uid"
    }
}
