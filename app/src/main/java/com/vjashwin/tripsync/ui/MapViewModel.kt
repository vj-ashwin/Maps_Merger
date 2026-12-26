package com.vjashwin.tripsync.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.location.LocationRepository
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.search.PlaceSearch
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.rooms.RoomRepository
import com.vjashwin.tripsync.service.LocationSharing
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

sealed interface MapContent {
    data object Loading : MapContent
    data object Failed : MapContent
    data class Ready(val room: Room, val locations: Map<String, MemberLocation>) : MapContent
}

data class DestinationUiState(
    val saving: Boolean = false,
    val searching: Boolean = false,
    val results: List<Place> = emptyList(),
    @StringRes val searchMessage: Int? = null,
    @StringRes val message: Int? = null,
)

class MapViewModel(
    private val rooms: RoomRepository,
    private val locations: LocationRepository,
    private val sharing: LocationSharing,
    private val places: PlaceSearch,
    private val code: String,
    private val uid: String,
) : ViewModel() {
    private val _content = MutableStateFlow<MapContent>(MapContent.Loading)
    val content: StateFlow<MapContent> = _content.asStateFlow()

    val sharingCode: StateFlow<String?> = sharing.code

    val online: StateFlow<Boolean> =
        rooms.online.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    fun tripName(tripCode: String): String =
        rooms.recents(uid).firstOrNull { it.code == tripCode }?.name ?: tripCode

    private val _destination = MutableStateFlow(DestinationUiState())
    val destination: StateFlow<DestinationUiState> = _destination.asStateFlow()

    private var observer: Job? = null

    init {
        load()
    }

    fun load() {
        observer?.cancel()
        _content.value = MapContent.Loading
        observer = viewModelScope.launch {
            // Offline with nothing cached, the listeners stay silent.
            val timeout = launch {
                delay(LOAD_TIMEOUT_MS)
                _content.value = MapContent.Failed
            }
            try {
                // Positions start empty, so a cached trip shows even without cached positions.
                val positions = locations.observe(code).onStart { emit(emptyMap()) }
                combine(rooms.observe(code), positions) { room, current ->
                    if (room == null) MapContent.Failed else MapContent.Ready(room, current)
                }.collect {
                    timeout.cancel()
                    _content.value = it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                timeout.cancel()
                Log.w(TAG, "Reading the map data failed: ${e.javaClass.simpleName}")
                _content.value = MapContent.Failed
            }
        }
    }

    fun search(query: String) {
        if (_destination.value.searching) return
        _destination.update {
            it.copy(searching = true, results = emptyList(), searchMessage = null)
        }
        viewModelScope.launch {
            try {
                val results = places.search(query.trim())
                _destination.update {
                    it.copy(
                        results = results,
                        searchMessage = if (results.isEmpty()) R.string.search_nothing else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _destination.update { it.copy(searchMessage = R.string.search_failed) }
            }
            _destination.update { it.copy(searching = false) }
        }
    }

    fun clearSearch() {
        _destination.update { it.copy(results = emptyList(), searchMessage = null) }
    }

    fun setDestination(place: Place) = changeDestination {
        // Same limit as the database rules.
        rooms.setDestination(code, uid, place.copy(name = place.name.trim().take(120)))
    }

    fun clearDestination() = changeDestination { rooms.clearDestination(code) }

    private fun changeDestination(change: suspend () -> Unit) {
        if (_destination.value.saving) return
        // Offline, the write would be queued and arrive at some unknown later time.
        if (!rooms.isOnline()) {
            _destination.update { it.copy(message = R.string.destination_offline) }
            return
        }
        _destination.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            val failed = try {
                change()
                false
            } catch (e: TimeoutCancellationException) {
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Saving the destination failed: ${e.javaClass.simpleName}")
                true
            }
            _destination.update {
                it.copy(saving = false, message = if (failed) R.string.destination_failed else null)
            }
        }
    }

    fun startSharing(): Boolean = sharing.start(code, uid)

    fun stopSharing() = sharing.stop()

    companion object {
        private const val TAG = "MapViewModel"
        private const val LOAD_TIMEOUT_MS = 15_000L

        fun factory(
            rooms: RoomRepository,
            locations: LocationRepository,
            sharing: LocationSharing,
            places: PlaceSearch,
            code: String,
            uid: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { MapViewModel(rooms, locations, sharing, places, code, uid) }
        }
    }
}
