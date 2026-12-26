package com.vjashwin.tripsync.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.data.rooms.RoomCodes
import com.vjashwin.tripsync.data.rooms.RoomRepository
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
    data object NoRoom : RoomContent
    data object LoadFailed : RoomContent
    data class InRoom(val room: Room) : RoomContent
}

data class RoomUiState(
    val content: RoomContent = RoomContent.Loading,
    val busy: Boolean = false,
    @StringRes val message: Int? = null,
)

class RoomViewModel(
    private val rooms: RoomRepository,
    private val profile: UserProfile,
) : ViewModel() {
    private val _state = MutableStateFlow(RoomUiState())
    val state: StateFlow<RoomUiState> = _state.asStateFlow()

    private var observer: Job? = null

    init {
        load()
    }

    fun load() {
        observer?.cancel()
        val code = rooms.savedCode(profile.uid)
        if (code == null) {
            _state.update { it.copy(content = RoomContent.NoRoom) }
            return
        }
        _state.update { it.copy(content = RoomContent.Loading) }
        observer = viewModelScope.launch {
            // The listener stays silent while offline with nothing cached.
            val timeout = launch {
                delay(LOAD_TIMEOUT_MS)
                _state.update { it.copy(content = RoomContent.LoadFailed) }
            }
            try {
                rooms.observe(code).collect { room ->
                    timeout.cancel()
                    if (room == null) {
                        tripEnded()
                    } else {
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
                    tripEnded()
                } else {
                    _state.update { it.copy(content = RoomContent.LoadFailed) }
                }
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
            rooms.create(trimmed, profile)
            load()
        }
    }

    fun join(code: String) {
        if (code.length != RoomCodes.LENGTH) {
            _state.update { it.copy(message = R.string.room_code_incomplete) }
            return
        }
        runAction(R.string.room_join_failed) {
            if (rooms.join(code, profile)) {
                load()
            } else {
                _state.update { it.copy(message = R.string.room_not_found) }
            }
        }
    }

    fun leave(room: Room) = runAction(R.string.room_leave_failed, onFailure = ::load) {
        observer?.cancel()
        rooms.leave(room.code, profile.uid)
        load()
    }

    fun endTrip(room: Room) = runAction(R.string.room_end_failed, onFailure = ::load) {
        observer?.cancel()
        rooms.endTrip(room.code, profile.uid)
        load()
    }

    /** Way out when the saved room can no longer be loaded. */
    fun forgetRoom() {
        rooms.forget(profile.uid)
        load()
    }

    private fun tripEnded() {
        rooms.forget(profile.uid)
        _state.update { it.copy(content = RoomContent.NoRoom, message = R.string.room_ended) }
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

        fun factory(rooms: RoomRepository, profile: UserProfile): ViewModelProvider.Factory =
            viewModelFactory { initializer { RoomViewModel(rooms, profile) } }
    }
}
