package com.vjashwin.tripsync.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.RecentTrip
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.data.rooms.RoomRepository
import com.vjashwin.tripsync.service.LocationSharing
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface RoomContent {
    data object Loading : RoomContent
    /** The trip list. */
    data object NoRoom : RoomContent
    data object Creating : RoomContent
    data object LoadFailed : RoomContent
    data class InRoom(val room: Room) : RoomContent
}

data class RoomUiState(
    val content: RoomContent = RoomContent.Loading,
    val recents: List<RecentTrip> = emptyList(),
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    val upToDate: Boolean = false,
    @StringRes val message: Int? = null,
)

class RoomViewModel(
    private val rooms: RoomRepository,
    private val profile: UserProfile,
    private val sharing: LocationSharing,
) : ViewModel() {
    private val _state = MutableStateFlow(RoomUiState())
    val state: StateFlow<RoomUiState> = _state.asStateFlow()

    /** The trip receiving this phone's location, whichever trip is on screen. */
    val sharingCode: StateFlow<String?> = sharing.code

    fun stopSharing() = sharing.stop()

    private var observer: Job? = null
    private var openCode: String? = null

    init {
        showList()
        viewModelScope.launch { syncRecents() }
    }

    private fun showList() {
        observer?.cancel()
        openCode = null
        _state.update {
            it.copy(
                content = RoomContent.NoRoom,
                recents = rooms.recents(profile.uid),
                upToDate = false,
            )
        }
    }

    fun showCreate() {
        _state.update { it.copy(content = RoomContent.Creating, message = null) }
    }

    /** Back from a trip or the create screen. The trip is not left. */
    fun backToList() {
        _state.update { it.copy(message = null) }
        showList()
    }

    fun retry() {
        openCode?.let(::openTrip)
    }

    fun openTrip(code: String) {
        observer?.cancel()
        openCode = code
        _state.update { it.copy(content = RoomContent.Loading, message = null, upToDate = false) }
        observer = viewModelScope.launch {
            // The listener stays silent while offline with nothing cached.
            val timeout = launch {
                delay(LOAD_TIMEOUT_MS)
                _state.update { it.copy(content = RoomContent.LoadFailed) }
            }
            var remembered = false
            try {
                rooms.observe(code).collect { room ->
                    timeout.cancel()
                    if (room == null) {
                        tripEnded(code)
                    } else {
                        if (!remembered) {
                            rooms.remember(profile.uid, code, room.name)
                            remembered = true
                            syncMyName(room)
                        }
                        _state.update { it.copy(content = RoomContent.InRoom(room)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                timeout.cancel()
                Log.w(TAG, "Reading room failed: ${e.javaClass.simpleName}")
                // Members lose read access the moment the owner ends the trip.
                if (isGone(code)) {
                    tripEnded(code)
                } else {
                    _state.update { it.copy(content = RoomContent.LoadFailed) }
                }
            }
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true, upToDate = false, message = null) }
        viewModelScope.launch {
            var checked = false
            if (!rooms.isOnline()) {
                _state.update { it.copy(message = R.string.no_internet) }
            } else if (!_state.value.busy) {
                when (val content = _state.value.content) {
                    is RoomContent.InRoom -> {
                        refreshRoom(content.room.code)
                        checked = true
                    }
                    RoomContent.NoRoom -> {
                        if (!syncRecents()) {
                            _state.update { it.copy(message = R.string.room_refresh_failed) }
                        }
                        checked = true
                    }
                    RoomContent.LoadFailed -> retry()
                    RoomContent.Loading, RoomContent.Creating -> Unit
                }
            }
            // A cached answer returns at once. The indicator only hides again if the screen
            // had time to see that refreshing started.
            delay(MIN_REFRESH_MS)
            // The connection may have dropped while fetching.
            val fetched = checked && rooms.isOnline()
            _state.update {
                it.copy(
                    refreshing = false,
                    upToDate = fetched && it.message == null,
                    message = if (checked && !fetched) R.string.no_internet else it.message,
                )
            }
        }
    }

    private fun syncMyName(room: Room) {
        val mine = room.members.firstOrNull { it.uid == profile.uid } ?: return
        if (mine.name == profile.name) return
        viewModelScope.launch {
            try {
                rooms.updateMemberName(room.code, profile.uid, profile.name)
            } catch (e: TimeoutCancellationException) {
                _state.update { it.copy(message = R.string.name_failed) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Updating member name failed: ${e.javaClass.simpleName}")
                _state.update { it.copy(message = R.string.name_failed) }
            }
        }
    }

    fun create(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(message = R.string.room_name_missing) }
            return
        }
        runAction(R.string.room_create_failed) {
            openTrip(rooms.create(trimmed, profile))
        }
    }

    fun join(input: String) {
        val code = rooms.codes.parse(input)
        if (code == null) {
            _state.update { it.copy(message = R.string.room_code_invalid) }
            return
        }
        runAction(R.string.room_join_failed) {
            if (rooms.join(code, profile)) {
                openTrip(code)
            } else {
                rooms.removeRecent(profile.uid, code)
                _state.update {
                    it.copy(recents = rooms.recents(profile.uid), message = R.string.room_not_found)
                }
            }
        }
    }

    fun leave(room: Room) = runAction(R.string.room_leave_failed, onFailure = ::retry) {
        observer?.cancel()
        sharing.stopIf(room.code)
        rooms.leave(room.code, profile.uid)
        showList()
    }

    fun endTrip(room: Room) = runAction(R.string.room_end_failed, onFailure = ::retry) {
        observer?.cancel()
        sharing.stopIf(room.code)
        rooms.endTrip(room.code, profile.uid)
        showList()
    }

    /** Way out when a listed trip can no longer be loaded. */
    fun forgetRoom() {
        openCode?.let { rooms.removeRecent(profile.uid, it) }
        showList()
    }

    private suspend fun refreshRoom(code: String) {
        // The trip may have been left or switched while waiting.
        fun stillShown() = (_state.value.content as? RoomContent.InRoom)?.room?.code == code
        try {
            val room = rooms.fetch(code)
            if (!stillShown()) return
            if (room == null) {
                tripEnded(code)
            } else {
                _state.update { it.copy(content = RoomContent.InRoom(room)) }
            }
        } catch (e: TimeoutCancellationException) {
            _state.update { it.copy(message = R.string.room_refresh_failed) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Refreshing room failed: ${e.javaClass.simpleName}")
            val gone = isGone(code)
            if (!stillShown()) return
            if (gone) {
                tripEnded(code)
            } else {
                _state.update { it.copy(message = R.string.room_refresh_failed) }
            }
        }
    }

    /** Returns false if the server could not be reached; the phone's list stays. */
    private suspend fun syncRecents(): Boolean = try {
        val recents = rooms.syncRecents(profile.uid)
        _state.update { it.copy(recents = recents) }
        true
    } catch (e: TimeoutCancellationException) {
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Syncing recent trips failed: ${e.javaClass.simpleName}")
        false
    }

    private fun tripEnded(code: String) {
        if (sharing.session()?.code == code) sharing.clear()
        rooms.removeRecent(profile.uid, code)
        _state.update { it.copy(message = R.string.room_ended) }
        showList()
    }

    private suspend fun isGone(code: String): Boolean = try {
        !rooms.exists(code)
    } catch (e: TimeoutCancellationException) {
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private fun runAction(
        @StringRes failure: Int,
        onFailure: () -> Unit = {},
        action: suspend () -> Unit,
    ) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val failed = try {
                action()
                false
            } catch (e: TimeoutCancellationException) {
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Room action failed: ${e.javaClass.simpleName}")
                true
            }
            if (failed) {
                onFailure()
                _state.update { it.copy(message = failure) }
            }
            _state.update { it.copy(busy = false) }
        }
    }

    companion object {
        private const val TAG = "RoomViewModel"
        private const val LOAD_TIMEOUT_MS = 15_000L
        private const val MIN_REFRESH_MS = 600L

        fun factory(
            rooms: RoomRepository,
            profile: UserProfile,
            sharing: LocationSharing,
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { RoomViewModel(rooms, profile, sharing) } }
    }
}
