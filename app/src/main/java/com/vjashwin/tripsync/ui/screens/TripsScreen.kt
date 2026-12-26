@file:OptIn(ExperimentalMaterial3Api::class)

package com.vjashwin.tripsync.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.RecentTrip
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.ui.ProfileState
import com.vjashwin.tripsync.ui.TripsUiState
import com.vjashwin.tripsync.ui.components.AppScreen
import com.vjashwin.tripsync.ui.components.LoadingContent
import com.vjashwin.tripsync.ui.components.MemberAvatar
import com.vjashwin.tripsync.ui.components.MessageContent
import com.vjashwin.tripsync.ui.components.NoticeEffect
import com.vjashwin.tripsync.ui.components.ScreenColumn
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.components.SharingBanner
import com.vjashwin.tripsync.ui.components.WarningBanner
import com.vjashwin.tripsync.ui.components.clipboardText
import com.vjashwin.tripsync.ui.theme.Spacing
import com.vjashwin.tripsync.ui.theme.TripSyncTheme

// Longer than any code. Bigger input is refused rather than cut into a different code.
private const val MAX_CODE_INPUT = 40

/** The first screen. The profile button works in every state, so signing out always does too. */
@Composable
fun TripsScreen(
    profile: ProfileState,
    state: TripsUiState,
    snackbar: SnackbarHostState,
    parseCode: (String) -> String?,
    onOpen: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: (String) -> Unit,
    onInputChanged: () -> Unit,
    onRefresh: () -> Unit,
    onNoticeShown: () -> Unit,
    onStopSharing: () -> Unit,
    onRetryProfile: () -> Unit,
    onRename: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    val ready = (profile as? ProfileState.Ready)?.profile
    var showingProfile by rememberSaveable { mutableStateOf(false) }
    var joining by rememberSaveable { mutableStateOf(false) }
    NoticeEffect(state.notice, snackbar, onNoticeShown)
    LaunchedEffect(state.opened) {
        if (state.opened != null) joining = false
    }

    AppScreen(
        title = stringResource(R.string.room_recent),
        snackbar = snackbar,
        actions = {
            val label = stringResource(R.string.profile_open)
            IconButton(
                onClick = { showingProfile = true },
                modifier = Modifier.semantics { contentDescription = label },
            ) {
                if (ready != null) {
                    MemberAvatar(ready.name, ready.color, size = 36.dp)
                } else {
                    Icon(painterResource(R.drawable.ic_person), null)
                }
            }
        },
    ) { padding ->
        when (profile) {
            ProfileState.Loading ->
                LoadingContent(R.string.profile_loading, Modifier.padding(padding))

            ProfileState.Error -> MessageContent(
                text = R.string.profile_error,
                action = R.string.retry,
                onAction = onRetryProfile,
                modifier = Modifier.padding(padding),
            )

            is ProfileState.Ready -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = onRefresh,
            ) {
                ScreenColumn(padding) {
                    TripList(
                        state = state,
                        onOpen = onOpen,
                        onOpenMap = onOpenMap,
                        onCreate = onCreate,
                        onJoin = {
                            onInputChanged()
                            joining = true
                        },
                        onStopSharing = onStopSharing,
                    )
                }
            }
        }
    }

    if (showingProfile) {
        ProfileSheet(
            profile = ready,
            onRename = onRename,
            onSignOut = {
                showingProfile = false
                onSignOut()
            },
            onClose = { showingProfile = false },
        )
    }
    if (joining) {
        JoinSheet(state, parseCode, onJoin, onInputChanged, onClose = { joining = false })
    }
}

@Composable
private fun TripList(
    state: TripsUiState,
    onOpen: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onStopSharing: () -> Unit,
) {
    if (!state.online) WarningBanner(stringResource(R.string.offline_trips))
    state.sharingCode?.let { code ->
        SharingBanner(state.sharingName, onStopSharing, onOpenMap = { onOpenMap(code) })
    }
    if (state.trips.isEmpty()) {
        Text(
            text = stringResource(R.string.room_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Spacing.l),
        )
    }
    state.trips.forEach { trip ->
        TripCard(trip, sharing = trip.code == state.sharingCode, onClick = { onOpen(trip.code) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Button(onClick = onCreate, enabled = !state.busy, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.room_create))
        }
        OutlinedButton(onClick = onJoin, enabled = !state.busy, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.room_join))
        }
    }
}

@Composable
private fun TripCard(trip: RecentTrip, sharing: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = trip.name.ifBlank { trip.code },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = trip.code,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = openedText(trip.lastOpened),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (sharing) Tag(stringResource(R.string.trip_tag_sharing))
        }
    }
}

@Composable
internal fun Tag(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
        )
    }
}

@Composable
private fun openedText(time: Long): String {
    val now = System.currentTimeMillis()
    if (now - time < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.trip_opened_now)
    val ago = DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS)
    return stringResource(R.string.trip_opened, ago.toString().replaceFirstChar { it.lowercase() })
}

@Composable
private fun JoinSheet(
    state: TripsUiState,
    parseCode: (String) -> String?,
    onJoin: (String) -> Unit,
    onInputChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf("") }
    var pasteRejected by rememberSaveable { mutableStateOf(false) }
    val error = if (pasteRejected) R.string.room_paste_invalid else state.inputError
    val canJoin = code.isNotBlank() && !state.busy

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(
                text = stringResource(R.string.room_join),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            OutlinedTextField(
                value = code,
                onValueChange = {
                    if (it.length <= MAX_CODE_INPUT) {
                        code = it.uppercase()
                        pasteRejected = false
                        onInputChanged()
                    }
                },
                label = { Text(stringResource(R.string.room_code_label)) },
                supportingText = error?.let { { Text(stringResource(it)) } },
                isError = error != null,
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val parsed = clipboardText(context)?.let(parseCode)
                            pasteRejected = parsed == null
                            onInputChanged()
                            if (parsed != null) code = parsed
                        },
                    ) {
                        Text(stringResource(R.string.paste))
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (canJoin) onJoin(code) }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                onClick = { onJoin(code) },
                enabled = canJoin,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.room_join))
            }
        }
    }
}

@Composable
private fun PreviewTrips(profile: ProfileState, state: TripsUiState) {
    TripSyncTheme {
        TripsScreen(
            profile, state, remember { SnackbarHostState() },
            { it }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }
}

private val previewProfile =
    ProfileState.Ready(UserProfile("me", "Asha", null, "#7B1FA2"))

@ScreenPreviews
@Composable
internal fun TripsPreview() = PreviewTrips(
    previewProfile,
    TripsUiState(
        trips = listOf(
            RecentTrip("MANGO-TIGER-RIVER", "Goa trip", System.currentTimeMillis()),
            RecentTrip("ABC234", "Weekend in Ooty", System.currentTimeMillis() - 86_400_000 * 2),
        ),
        sharingCode = "MANGO-TIGER-RIVER",
        sharingName = "Goa trip",
    ),
)

@ScreenPreviews
@Composable
internal fun TripsEmptyPreview() = PreviewTrips(previewProfile, TripsUiState(online = false))

@ScreenPreviews
@Composable
internal fun TripsErrorPreview() = PreviewTrips(ProfileState.Error, TripsUiState())
