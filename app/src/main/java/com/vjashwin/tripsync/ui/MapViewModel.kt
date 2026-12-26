package com.vjashwin.tripsync.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.data.location.LocationRepository
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.rooms.RoomRepository
import com.vjashwin.tripsync.service.LocationSharing
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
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

class MapViewModel(
    private val rooms: RoomRepository,
    private val locations: LocationRepository,
    private val sharing: LocationSharing,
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

    fun startSharing(): Boolean = sharing.start(code, uid)

    fun stopSharing() = sharing.stop()

    companion object {
        private const val TAG = "MapViewModel"
        private const val LOAD_TIMEOUT_MS = 15_000L

        fun factory(
            rooms: RoomRepository,
            locations: LocationRepository,
            sharing: LocationSharing,
            code: String,
            uid: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { MapViewModel(rooms, locations, sharing, code, uid) }
        }
    }
}
