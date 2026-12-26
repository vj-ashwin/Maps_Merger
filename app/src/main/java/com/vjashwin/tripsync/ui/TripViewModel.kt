package com.vjashwin.tripsync.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.data.rooms.TripUpdate
import com.vjashwin.tripsync.data.rooms.follow
import com.vjashwin.tripsync.util.attempt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TripUiState(
    val content: TripUpdate = TripUpdate.Loading,
    val sharingCode: String? = null,
    val sharingName: String = "",
    val online: Boolean = true,
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    @StringRes val notice: Int? = null,
    /** The user left or ended the trip. */
    val closed: Boolean = false,
)

class TripViewModel(
    private val backend: Backend.Ready,
    private val code: String,
    private val profile: UserProfile,
) : ViewModel() {
    private val rooms = backend.rooms
    private val local = MutableStateFlow(TripUiState())

    val state: StateFlow<TripUiState> = combine(
        local,
        backend.sharing.state,
        backend.connectivity.online,
    ) { current, sharing, online ->
        val active = sharing.activeCode
        current.copy(
            sharingCode = active,
            sharingName = active?.let { rooms.recents.nameOf(profile.uid, it) }.orEmpty(),
            online = online,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripUiState())

    private var observer: Job? = null

    init {
        load()
    }

    fun load() {
        observer?.cancel()
        observer = viewModelScope.launch {
            var opened = false
            rooms.follow(code).collect { update ->
                show(update)
                if (update is TripUpdate.Active && !opened) {
                    opened = true
                    rooms.recents.remember(profile.uid, code, update.room.name)
                    launch { syncMyName(update.room) }
                }
            }
        }
    }

    private fun show(update: TripUpdate) {
        if (update == TripUpdate.Ended) {
            backend.sharing.clearIf(code)
            rooms.recents.remove(profile.uid, code)
        }
        local.update { it.copy(content = update) }
    }

    private suspend fun syncMyName(room: Room) {
        val mine = room.members.firstOrNull { it.uid == profile.uid } ?: return
        if (mine.name == profile.name || !backend.connectivity.isOnline()) return
        val result = attempt(TAG, "Updating member name") {
            rooms.updateMemberName(code, profile.uid, profile.name)
        }
        if (result.isFailure) local.update { it.copy(notice = R.string.name_failed) }
    }

    fun refresh() {
        if (local.value.refreshing || local.value.busy) return
        local.update { it.copy(refreshing = true, notice = null) }
        viewModelScope.launch {
            val notice = if (backend.connectivity.isOnline()) fetch() else R.string.no_internet
            delay(MIN_REFRESH_MS)
            local.update { it.copy(refreshing = false, notice = notice) }
        }
    }

    private suspend fun fetch(): Int? {
        val result = attempt(TAG, "Refreshing a trip") { rooms.fetch(code) }
        val room = result.getOrNull()
        return when {
            room != null -> {
                show(TripUpdate.Active(room))
                R.string.room_up_to_date
            }
            result.isSuccess || rooms.isGone(code) -> {
                show(TripUpdate.Ended)
                null
            }
            else -> R.string.room_refresh_failed
        }
    }

    fun leave() = close(R.string.room_leave_failed) { rooms.leave(code, profile.uid) }

    fun endTrip() = close(R.string.room_end_failed) { rooms.endTrip(code, profile.uid) }

    private fun close(@StringRes failure: Int, action: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, notice = null) }
        // Access ends with the action, which must not look like a lost connection.
        observer?.cancel()
        viewModelScope.launch {
            backend.sharing.stopIf(code)
            val result = attempt(TAG, "Closing a trip", action)
            if (result.isFailure) load()
            local.update {
                it.copy(
                    busy = false,
                    closed = result.isSuccess,
                    notice = if (result.isFailure) failure else null,
                )
            }
        }
    }

    /** Way out when a listed trip can no longer be loaded. */
    fun forget() {
        rooms.recents.remove(profile.uid, code)
        local.update { it.copy(closed = true) }
    }

    fun noticeShown() = local.update { it.copy(notice = null) }

    fun stopSharing() = backend.sharing.stop()

    companion object {
        private const val TAG = "TripViewModel"

        fun factory(
            backend: Backend.Ready,
            code: String,
            profile: UserProfile,
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { TripViewModel(backend, code, profile) } }
    }
}
