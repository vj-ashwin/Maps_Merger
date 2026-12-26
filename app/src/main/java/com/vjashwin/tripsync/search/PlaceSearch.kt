package com.vjashwin.tripsync.search

import android.content.Context
import android.location.Geocoder
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.vjashwin.tripsync.BuildConfig
import com.vjashwin.tripsync.data.model.Place
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Place search with the phone's Geocoder, then the public Nominatim server. Nominatim's usage
 * policy allows only searches the user submits, one at a time, at most one per second, with a
 * User-Agent that identifies the app.
 */
class PlaceSearch(private val context: Context) {
    private val oneAtATime = Mutex()
    private var lastRequestAt = 0L

    /** Empty when nothing matches. Throws [IOException] when neither service can be reached. */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        geocoderOrEmpty(query).ifEmpty {
            try {
                nominatim(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Nominatim failed: ${e.javaClass.simpleName}")
                throw IOException("Place search is unavailable")
            }
        }
    }

    private suspend fun nominatim(query: String): List<Place> = oneAtATime.withLock {
        delay(lastRequestAt + MIN_GAP_MS - SystemClock.elapsedRealtime())
        lastRequestAt = SystemClock.elapsedRealtime()

        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=$LIMIT" +
            "&q=${Uri.encode(query)}"
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            val results = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            List(results.length()) { index ->
                val item = results.getJSONObject(index)
                Place(
                    name = item.getString("display_name"),
                    lat = item.getString("lat").toDouble(),
                    lng = item.getString("lon").toDouble(),
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    // The newer callback API needs Android 13; this one is fine off the main thread.
    @Suppress("DEPRECATION")
    private fun geocoderOrEmpty(query: String): List<Place> = try {
        Geocoder(context).getFromLocationName(query, LIMIT).orEmpty().map {
            Place(it.getAddressLine(0) ?: query, it.latitude, it.longitude)
        }
    } catch (e: IOException) {
        emptyList()
    }

    private companion object {
        const val TAG = "PlaceSearch"
        const val LIMIT = 5
        const val TIMEOUT_MS = 10_000
        const val MIN_GAP_MS = 1_100L
        val USER_AGENT = "TripSync/${BuildConfig.VERSION_NAME} " +
            "(${BuildConfig.APPLICATION_ID}; https://github.com/vj-ashwin/Maps_Merger)"
    }
}
