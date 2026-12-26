package com.vjashwin.tripsync.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.location.currentLocation
import com.vjashwin.tripsync.data.location.hasPreciseLocation
import com.vjashwin.tripsync.data.location.lastLocation
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.data.rooms.TripUpdate
import com.vjashwin.tripsync.data.rooms.follow
import com.vjashwin.tripsync.map.MapType
import com.vjashwin.tripsync.service.SharingState
import com.vjashwin.tripsync.util.attempt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CLOCK_TICK_MS = 15_000L

class MapViewModel(
    private val backend: Backend.Ready,
    private val code: String,
    private val uid: String,
    /** This phone's position: the last known one, then a fresh one. Empty without permission. */
    private val ownPositions: Flow<GeoPoint>,
) : ViewModel() {
    private val trip = MutableStateFlow<TripUpdate>(TripUpdate.Loading)
    private val positions = MutableStateFlow<Map<String, MemberLocation>>(emptyMap())
    private val ownFix = MutableStateFlow<GeoPoint?>(null)
    private val local = MutableStateFlow(MapUiState(type = backend.mapSettings.type))

    // Keeps "last seen" moving while nothing new arrives.
    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(CLOCK_TICK_MS)
        }
    }

    private val content = combine(trip, positions, ownFix, clock) { update, locations, fix, now ->
        when (update) {
            TripUpdate.Loading -> MapContent.Loading
            TripUpdate.Unavailable -> MapContent.Unavailable
            TripUpdate.Ended -> MapContent.Ended
            is TripUpdate.Active ->
                MapContent.Ready(mapTrip(update.room, locations, uid, fix, now))
        }
    }

    val state: StateFlow<MapUiState> = combine(
        local,
        content,
        backend.sharing.state,
        backend.connectivity.online,
    ) { current, content, sharing, online ->
        current.copy(
            content = content,
            online = online,
            sharing = when (sharing) {
                is SharingState.On -> if (sharing.code == code) Sharing.ON else Sharing.OFF
                is SharingState.Starting -> if (sharing.code == code) Sharing.STARTING else Sharing.OFF
                is SharingState.Failed -> if (sharing.code == code) Sharing.FAILED else Sharing.OFF
                SharingState.Off -> Sharing.OFF
            },
            sharingElsewhere = sharing.activeCode
                ?.takeIf { it != code }
                ?.let { backend.rooms.recents.nameOf(uid, it) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    private var observer: Job? = null

    init {
        load()
        // Without sharing there is no stored position to measure distances from.
        viewModelScope.launch { ownPositions.collect { ownFix.value = it } }
    }

    fun load() {
        observer?.cancel()
        observer = viewModelScope.launch {
            launch {
                attempt(TAG, "Reading positions") {
                    backend.locations.observe(code).collect { positions.value = it }
                }
            }
            var opened = false
            backend.rooms.follow(code).collect { update ->
                trip.value = update
                if (update is TripUpdate.Active && !opened) {
                    // A notification can open the map without passing the trip screen.
                    opened = true
                    backend.rooms.recents.remember(uid, code, update.room.name)
                }
                if (update == TripUpdate.Ended) {
                    backend.sharing.clearIf(code)
                    backend.rooms.recents.remove(uid, code)
                }
            }
        }
    }

    fun setType(type: MapType) {
        backend.mapSettings.type = type
        local.update { it.copy(type = type) }
    }

    fun select(memberUid: String?) = local.update { it.copy(selectedUid = memberUid) }

    /** Marks a spot for the owner to check and name before everyone gets it. */
    fun propose(place: Place) {
        val trip = (state.value.content as? MapContent.Ready)?.trip ?: return
        local.update {
            if (trip.isOwner) {
                it.copy(candidate = place, selectedUid = null)
            } else {
                it.copy(notice = R.string.destination_owner_only)
            }
        }
    }

    fun dropCandidate() = local.update { it.copy(candidate = null) }

    fun saveCandidate(name: String) {
        val place = local.value.candidate ?: return
        changeDestination {
            // Same limit as the database rules.
            backend.destinations.set(code, uid, place.copy(name = name.trim().take(MAX_PLACE_NAME)))
            dropCandidate()
        }
    }

    fun clearDestination() = changeDestination { backend.destinations.clear(code) }

    private fun changeDestination(change: suspend () -> Unit) {
        if (local.value.saving) return
        // Offline, the write would be queued and arrive at some unknown later time.
        if (!backend.connectivity.isOnline()) {
            local.update { it.copy(notice = R.string.destination_offline) }
            return
        }
        local.update { it.copy(saving = true, notice = null) }
        viewModelScope.launch {
            val result = attempt(TAG, "Saving the destination", change)
            local.update {
                it.copy(
                    saving = false,
                    notice = if (result.isFailure) R.string.destination_failed else it.notice,
                )
            }
        }
    }

    fun search(query: String) {
        if (local.value.search.running || query.isBlank()) return
        local.update { it.copy(search = SearchState(running = true)) }
        viewModelScope.launch {
            val found = attempt(TAG, "Place search") { backend.places.search(query.trim()) }
            val results = found.getOrDefault(emptyList())
            @StringRes val message = when {
                found.isFailure -> R.string.search_failed
                results.isEmpty() -> R.string.search_nothing
                else -> null
            }
            local.update { it.copy(search = SearchState(results = results, message = message)) }
        }
    }

    fun clearSearch() = local.update {
        if (it.search.running) it else it.copy(search = SearchState())
    }

    fun noticeShown() = local.update { it.copy(notice = null) }

    fun startSharing() = backend.sharing.start(code, uid)

    fun stopSharing() = backend.sharing.stop()

    companion object {
        private const val TAG = "MapViewModel"

        fun factory(
            context: Context,
            backend: Backend.Ready,
            code: String,
            uid: String,
        ): ViewModelProvider.Factory {
            val app = context.applicationContext
            val ownPositions = flow {
                if (!app.hasPreciseLocation()) return@flow
                // A fresh fix can take 20 seconds indoors.
                lastLocation(app)?.let { emit(GeoPoint(it.latitude, it.longitude)) }
                currentLocation(app)?.let { emit(GeoPoint(it.latitude, it.longitude)) }
            }
            return viewModelFactory {
                initializer { MapViewModel(backend, code, uid, ownPositions) }
            }
        }
    }
}
