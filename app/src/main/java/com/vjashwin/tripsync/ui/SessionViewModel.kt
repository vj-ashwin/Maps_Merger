package com.vjashwin.tripsync.ui

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.SetupProblem
import com.vjashwin.tripsync.data.model.UserProfile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ProfileState {
    data object Loading : ProfileState
    data class Ready(val profile: UserProfile) : ProfileState
    data object Error : ProfileState
}

data class SessionUiState(
    val signedIn: Boolean = false,
    val setupProblem: SetupProblem? = null,
    val signingIn: Boolean = false,
    @StringRes val signInError: Int? = null,
    val profile: ProfileState = ProfileState.Loading,
    @StringRes val nameError: Int? = null,
    /** Code from a join link, waiting for the user to confirm. */
    val pendingCode: String? = null,
)

class SessionViewModel(private val backend: Backend) : ViewModel() {
    private val _state = MutableStateFlow(
        when (backend) {
            is Backend.Ready -> SessionUiState(signedIn = backend.auth.currentUser != null)
            is Backend.NotConfigured -> SessionUiState(setupProblem = backend.problem)
        },
    )
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private val profileAttempt = MutableStateFlow(0)

    init {
        if (backend is Backend.Ready) observeSession(backend)
    }

    private fun observeSession(backend: Backend.Ready) {
        viewModelScope.launch {
            combine(
                backend.auth.user.distinctUntilChangedBy { it?.uid },
                profileAttempt,
            ) { user, _ -> user }
                .collectLatest { user ->
                    _state.update {
                        it.copy(signedIn = user != null, profile = ProfileState.Loading)
                    }
                    if (user == null) return@collectLatest

                    val profile = try {
                        ProfileState.Ready(backend.profiles.saveProfile(user))
                    } catch (e: TimeoutCancellationException) {
                        ProfileState.Error
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Saving profile failed: ${e.javaClass.simpleName}")
                        ProfileState.Error
                    }
                    _state.update { it.copy(profile = profile) }
                }
        }
    }

    fun signIn(activityContext: Context) {
        val ready = backend as? Backend.Ready ?: return
        if (_state.value.signingIn) return
        _state.update { it.copy(signingIn = true, signInError = null) }

        viewModelScope.launch {
            val error = try {
                ready.auth.signInWithGoogle(activityContext)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                // Some phones also report a wrong SHA-1 as a cancellation.
                R.string.sign_in_cancelled
            } catch (e: NoCredentialException) {
                R.string.sign_in_no_account
            } catch (e: Exception) {
                Log.w(TAG, "Google sign-in failed: ${e.javaClass.simpleName}")
                R.string.sign_in_failed
            }
            _state.update { it.copy(signingIn = false, signInError = error) }
        }
    }

    fun signOut(context: Context) {
        val ready = backend as? Backend.Ready ?: return
        val appContext = context.applicationContext
        // While still signed in, so the database accepts the cleanup.
        ready.sharing.stop()
        viewModelScope.launch {
            try {
                ready.auth.signOut(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Firebase is already signed out; only the saved account choice remains.
                Log.w(TAG, "Clearing credential state failed: ${e.javaClass.simpleName}")
            }
        }
    }

    fun rename(input: String) {
        val ready = backend as? Backend.Ready ?: return
        val profile = (_state.value.profile as? ProfileState.Ready)?.profile ?: return
        val name = input.trim().take(MAX_NAME_LENGTH)
        if (name.isEmpty() || name == profile.name) return
        _state.update { it.copy(nameError = null) }

        viewModelScope.launch {
            try {
                ready.profiles.rename(profile.uid, name)
                _state.update { it.copy(profile = ProfileState.Ready(profile.copy(name = name))) }
                ready.rooms.savedCode(profile.uid)?.let {
                    ready.rooms.updateMemberName(it, profile.uid, name)
                }
            } catch (e: TimeoutCancellationException) {
                _state.update { it.copy(nameError = R.string.name_failed) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Renaming failed: ${e.javaClass.simpleName}")
                _state.update { it.copy(nameError = R.string.name_failed) }
            }
        }
    }

    fun openLink(code: String) {
        _state.update { it.copy(pendingCode = code.take(MAX_CODE_LENGTH)) }
    }

    fun clearPendingCode() {
        _state.update { it.copy(pendingCode = null) }
    }

    fun retryProfile() {
        profileAttempt.update { it + 1 }
    }

    companion object {
        private const val TAG = "SessionViewModel"
        private const val MAX_NAME_LENGTH = 30
        private const val MAX_CODE_LENGTH = 40

        fun factory(backend: Backend): ViewModelProvider.Factory = viewModelFactory {
            initializer { SessionViewModel(backend) }
        }
    }
}
