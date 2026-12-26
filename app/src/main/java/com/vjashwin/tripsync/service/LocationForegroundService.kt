package com.vjashwin.tripsync.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.MainActivity
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.TripSyncApp
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.util.TrackingThresholds
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LocationForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var membership: Job? = null
    private var client: FusedLocationProviderClient? = null
    private var callback: LocationCallback? = null

    private var lastWritten: Location? = null
    private var lastWrittenAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val backend = (application as TripSyncApp).backend as? Backend.Ready
        if (backend == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Must happen first: Android kills a foreground-service start that does not do this.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                } else {
                    0
                },
            )
        } catch (e: Exception) {
            // Restarting from the background is refused without "Allow all the time".
            Log.w(TAG, "Foreground start refused: ${e.javaClass.simpleName}")
            backend.sharing.clear()
            return START_NOT_STICKY
        }

        val session = backend.sharing.session()
        if (intent?.action == ACTION_STOP || session == null ||
            backend.auth.currentUser?.uid != session.uid
        ) {
            backend.sharing.stop()
            stopSelf()
            return START_NOT_STICKY
        }

        stopUpdates()
        if (!startUpdates(backend, session)) {
            backend.sharing.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        backend.sharing.onServiceRunning(session.code)
        backend.locations.startSharing(session.code, session.uid)
        watchMembership(backend, session)
        return START_STICKY
    }

    override fun onDestroy() {
        stopUpdates()
        scope.cancel()
        ((application as TripSyncApp).backend as? Backend.Ready)?.sharing?.onServiceStopped()
        super.onDestroy()
    }

    // Permission is checked by the screen; a revoked one is caught here.
    @SuppressLint("MissingPermission")
    private fun startUpdates(backend: Backend.Ready, session: SharingSession): Boolean {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            TrackingThresholds.REQUEST_INTERVAL_MS,
        ).build()
        val listener = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { publish(backend, session, it) }
            }
        }
        return try {
            val provider = LocationServices.getFusedLocationProviderClient(this)
            provider.requestLocationUpdates(request, listener, Looper.getMainLooper())
            client = provider
            callback = listener
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission is missing")
            false
        }
    }

    private fun stopUpdates() {
        callback?.let { client?.removeLocationUpdates(it) }
        callback = null
        membership?.cancel()
        lastWritten = null
    }

    private fun publish(backend: Backend.Ready, session: SharingSession, location: Location) {
        val now = SystemClock.elapsedRealtime()
        val previous = lastWritten
        if (previous != null &&
            !TrackingThresholds.shouldWrite(now - lastWrittenAt, previous.distanceTo(location))
        ) {
            return
        }
        lastWritten = location
        lastWrittenAt = now

        val battery = getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        backend.locations.write(
            session.code,
            session.uid,
            MemberLocation(
                lat = location.latitude,
                lng = location.longitude,
                accuracy = location.accuracy,
                speed = location.speed,
                bearing = location.bearing,
                battery = battery,
                ts = location.time,
            ),
        )
    }

    /** Stops the service if the owner ends the trip while the app is closed. */
    private fun watchMembership(backend: Backend.Ready, session: SharingSession) {
        membership = scope.launch {
            try {
                backend.locations.observeMembership(session.code, session.uid).collect { member ->
                    if (!member) backend.sharing.clear()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lost access to the trip: ${e.javaClass.simpleName}")
                backend.sharing.clear()
            }
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_location),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, LocationForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_location)
            .setContentTitle(getString(R.string.sharing_notification_title))
            .setContentText(getString(R.string.sharing_notification_body))
            .setContentIntent(open)
            .addAction(0, getString(R.string.sharing_stop), stop)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val TAG = "LocationService"
        const val CHANNEL_ID = "location_sharing"
        const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "com.vjashwin.tripsync.STOP_SHARING"
    }
}
