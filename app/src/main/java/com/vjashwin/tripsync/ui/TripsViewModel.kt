package com.vjashwin.tripsync.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.RecentTrip
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.util.attempt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A cached answer returns at once; the refresh indicator needs time to be seen. */
internal const val MIN_REFRESH_MS = 600L

data class TripsUiState(
    val trips: List<RecentTrip> = emptyList(),
    val sharingCode: String? = null,
    val sharingName: String = "",
    val online: Boolean = true,
    /** Creating or joining. */
    val busy: Boolean = false,
    val refreshing: Boolean = false,
    /** Shown under the field that caused it. */
    @StringRes val inputError: Int? = null,
    @StringRes val notice: Int? = null,
    /** A trip just created or joined, to be opened. */
    val opened: String? = null,
)

/** The trip list, and creating and joining trips. */
class TripsViewModel(private val backend: Backend.Ready, private val uid: String) : ViewModel() {
    private val rooms = backend.rooms
    private val local = MutableStateFlow(TripsUiState())

    val state: StateFlow<TripsUiState> = combine(
        local,
        rooms.recents.observe(uid),
        backend.sharing.state,
        backend.connectivity.online,
    ) { current, trips, sharing, online ->
        val code = sharing.activeCode
        current.copy(
            trips = trips,
            sharingCode = code,
            sharingName = code?.let { rooms.recents.nameOf(uid, it) }.orEmpty(),
            online = online,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        TripsUiState(trips = rooms.recents.observe(uid).value),
    )

    init {
        viewModelScope.launch { sync() }
    }

    private suspend fun sync(): Boolean =
        attempt(TAG, "Syncing trips") { rooms.syncRecents(uid) }.isSuccess

    fun refresh() {
        if (local.value.refreshing) return
        local.update { it.copy(refreshing = true, notice = null) }
        viewModelScope.launch {
            val notice = when {
                !backend.connectivity.isOnline() -> R.string.no_internet
                sync() -> R.string.room_up_to_date
                else -> R.string.room_refresh_failed
            }
            delay(MIN_REFRESH_MS)
            local.update { it.copy(refreshing = false, notice = notice) }
        }
    }

    // The profile is passed in, because the name can change while this list is open.
    fun create(name: String, profile: UserProfile) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        run(R.string.room_create_failed) { rooms.create(trimmed, profile) }
    }

    /** A join link has no field to show an error under, so [fromLink] makes it a notice. */
    fun join(input: String, profile: UserProfile, fromLink: Boolean = false) {
        fun fail(@StringRes message: Int) = local.update {
            if (fromLink) it.copy(notice = message) else it.copy(inputError = message)
        }
        val code = rooms.codes.parse(input)
        if (code == null) {
            fail(R.string.room_code_invalid)
            return
        }
        run(R.string.room_join_failed, ::fail) {
            if (rooms.join(code, profile)) {
                code
            } else {
                rooms.recents.remove(uid, code)
                fail(R.string.room_not_found)
                null
            }
        }
    }

    private fun run(
        @StringRes failure: Int,
        fail: (Int) -> Unit = { message -> local.update { it.copy(inputError = message) } },
        action: suspend () -> String?,
    ) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, inputError = null) }
        viewModelScope.launch {
            val result = attempt(TAG, "Trip action", action)
            if (result.isFailure) fail(failure)
            local.update { it.copy(busy = false, opened = result.getOrNull()) }
        }
    }

    fun openedShown() = local.update { it.copy(opened = null) }

    fun noticeShown() = local.update { it.copy(notice = null) }

    fun clearInputError() = local.update { it.copy(inputError = null) }

    fun stopSharing() = backend.sharing.stop()

    companion object {
        private const val TAG = "TripsViewModel"

        fun factory(backend: Backend.Ready, uid: String): ViewModelProvider.Factory =
            viewModelFactory { initializer { TripsViewModel(backend, uid) } }
    }
}
