package com.vjashwin.tripsync.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val FIX_TIMEOUT_MS = 20_000L

fun Context.hasPreciseLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

/** What the phone already knows, at once. The caller must already hold location permission. */
@SuppressLint("MissingPermission")
suspend fun lastLocation(context: Context): Location? = try {
    LocationServices.getFusedLocationProviderClient(context).lastLocation.await()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/** One GPS fix, which needs no internet. The caller must already hold location permission. */
@SuppressLint("MissingPermission")
suspend fun currentLocation(context: Context): Location? = try {
    val client = LocationServices.getFusedLocationProviderClient(context)
    withTimeoutOrNull(FIX_TIMEOUT_MS) {
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
    } ?: client.lastLocation.await()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
