package com.vjashwin.tripsync.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.ui.RoomContent
import com.vjashwin.tripsync.ui.RoomUiState
import com.vjashwin.tripsync.ui.components.SharingBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomScreen(
    state: RoomUiState,
    uid: String,
    sharingCode: String?,
    onStopSharing: () -> Unit,
    parseCode: (String) -> String?,
    onCreate: (String) -> Unit,
    onJoin: (String) -> Unit,
    onOpen: (String) -> Unit,
    onOpenMap: (String) -> Unit,
    onShowCreate: () -> Unit,
    onBackToList: () -> Unit,
    onLeave: (Room) -> Unit,
    onEndTrip: (Room) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onForget: () -> Unit,
    onBack: () -> Unit,
) {
    // System back goes to the trip list first, then Home.
    val onList = state.content == RoomContent.NoRoom
    BackHandler(enabled = !onList, onBack = onBackToList)

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (sharingCode != null) {
                val name = state.recents.firstOrNull { it.code == sharingCode }?.name ?: sharingCode
                SharingBanner(name, onStopSharing)
                Spacer(Modifier.height(16.dp))
            }
            state.message?.let {
                Text(text = stringResource(it), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(16.dp))
            }
            if (state.upToDate) {
                Text(
                    text = stringResource(R.string.room_up_to_date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
            }
            if (state.busy) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
            }

            when (val content = state.content) {
                RoomContent.Loading -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.room_loading))
                }

                RoomContent.NoRoom ->
                    TripList(
                        state.recents,
                        sharingCode,
                        state.busy,
                        parseCode,
                        onOpen,
                        onShowCreate,
                        onJoin,
                    )

                RoomContent.Creating -> CreateTrip(state.busy, onCreate)

                RoomContent.LoadFailed -> {
                    Text(stringResource(R.string.room_load_failed))
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                    TextButton(onClick = onForget) { Text(stringResource(R.string.room_forget)) }
                }

                is RoomContent.InRoom -> {
                    if (sharingCode != content.room.code) {
                        Text(
                            text = stringResource(R.string.not_sharing_here),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    ActiveTrip(content.room, uid, state.busy, onOpenMap, onLeave, onEndTrip)
                }
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = if (onList) onBack else onBackToList) {
                Text(stringResource(R.string.back))
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    @StringRes title: Int,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
