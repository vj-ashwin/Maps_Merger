package com.vjashwin.tripsync

import android.annotation.SuppressLint
import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.FirebaseDatabase
import com.vjashwin.tripsync.data.ConnectivityMonitor
import com.vjashwin.tripsync.data.auth.AuthRepository
import com.vjashwin.tripsync.data.auth.ProfileRepository
import com.vjashwin.tripsync.data.location.LocationRepository
import com.vjashwin.tripsync.data.rooms.DestinationRepository
import com.vjashwin.tripsync.data.rooms.RecentTripsStore
import com.vjashwin.tripsync.data.rooms.RoomCodes
import com.vjashwin.tripsync.data.rooms.RoomRepository
import com.vjashwin.tripsync.map.MapSettings
import com.vjashwin.tripsync.search.PlaceSearch
import com.vjashwin.tripsync.service.LocationSharing

/** What is still missing from the Firebase setup. */
enum class SetupProblem { NO_CONFIG_FILE, NO_WEB_CLIENT_ID, NO_DATABASE_URL }

sealed interface Backend {
    class Ready(
        val auth: AuthRepository,
        val profiles: ProfileRepository,
        val connectivity: ConnectivityMonitor,
        val rooms: RoomRepository,
        val destinations: DestinationRepository,
        val locations: LocationRepository,
        val sharing: LocationSharing,
        val places: PlaceSearch,
        val mapSettings: MapSettings,
    ) : Backend
    class NotConfigured(val problem: SetupProblem) : Backend
}

class TripSyncApp : Application() {
    lateinit var backend: Backend
        private set

    override fun onCreate() {
        super.onCreate()
        backend = createBackend()
    }

    // default_web_client_id is generated from google-services.json. A direct R.string
    // reference would stop the project compiling on a machine without that file.
    @SuppressLint("DiscouragedApi")
    private fun createBackend(): Backend {
        if (FirebaseApp.getApps(this).isEmpty()) {
            return Backend.NotConfigured(SetupProblem.NO_CONFIG_FILE)
        }

        val clientIdRes = resources.getIdentifier("default_web_client_id", "string", packageName)
        if (clientIdRes == 0) return Backend.NotConfigured(SetupProblem.NO_WEB_CLIENT_ID)

        val database = try {
            // Persistence must be enabled before the database is used for anything else.
            FirebaseDatabase.getInstance().apply { setPersistenceEnabled(true) }
        } catch (e: DatabaseException) {
            return Backend.NotConfigured(SetupProblem.NO_DATABASE_URL)
        }

        val locations = LocationRepository(database)

        return Backend.Ready(
            locations = locations,
            places = PlaceSearch(this),
            sharing = LocationSharing(this, locations),
            auth = AuthRepository(FirebaseAuth.getInstance(), getString(clientIdRes)),
            profiles = ProfileRepository(this, database),
            connectivity = ConnectivityMonitor(this),
            rooms = RoomRepository(
                database,
                RoomCodes(resources.openRawResource(R.raw.room_words).bufferedReader().readLines()),
                RecentTripsStore(this, database),
            ),
            destinations = DestinationRepository(database),
            mapSettings = MapSettings(this),
        )
    }
}
