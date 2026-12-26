@file:OptIn(ExperimentalMaterial3Api::class)

package com.vjashwin.tripsync.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.BuildConfig
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.data.rooms.TripUpdate
import com.vjashwin.tripsync.ui.TripUiState
import com.vjashwin.tripsync.ui.components.AppScreen
import com.vjashwin.tripsync.ui.components.ConfirmDialog
import com.vjashwin.tripsync.ui.components.LoadingContent
import com.vjashwin.tripsync.ui.components.MemberAvatar
import com.vjashwin.tripsync.ui.components.MessageContent
import com.vjashwin.tripsync.ui.components.NoticeEffect
import com.vjashwin.tripsync.ui.components.QrCode
import com.vjashwin.tripsync.ui.components.ScreenColumn
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.components.SectionTitle
import com.vjashwin.tripsync.ui.components.SharingBanner
import com.vjashwin.tripsync.ui.components.WarningBanner
import com.vjashwin.tripsync.ui.components.copyText
import com.vjashwin.tripsync.ui.components.navigateTo
import com.vjashwin.tripsync.ui.theme.Spacing
import com.vjashwin.tripsync.ui.theme.TripSyncTheme
import kotlinx.coroutines.launch

@Composable
fun TripScreen(
    state: TripUiState,
    code: String,
    uid: String,
    onOpenMap: () -> Unit,
    onLeave: () -> Unit,
    onEndTrip: () -> Unit,
    onStopSharing: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onForget: () -> Unit,
    onNoticeShown: () -> Unit,
    onBack: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val room = (state.content as? TripUpdate.Active)?.room
    NoticeEffect(state.notice, snackbar, onNoticeShown)

    AppScreen(
        title = room?.name?.ifBlank { code } ?: code,
        onBack = onBack,
        snackbar = snackbar,
        actions = {
            if (room != null) {
                CloseTripMenu(isOwner = room.ownerUid == uid, !state.busy, onLeave, onEndTrip)
            }
        },
    ) { padding ->
        when (state.content) {
            TripUpdate.Loading -> LoadingContent(R.string.room_loading, Modifier.padding(padding))

            TripUpdate.Unavailable -> MessageContent(
                text = R.string.room_load_failed,
                action = R.string.retry,
                onAction = onRetry,
                modifier = Modifier.padding(padding),
                secondAction = R.string.room_forget,
                onSecondAction = onForget,
            )

            TripUpdate.Ended -> MessageContent(
                text = R.string.room_ended,
                action = R.string.trips_show,
                onAction = onBack,
                modifier = Modifier.padding(padding),
            )

            is TripUpdate.Active -> PullToRefreshBox(state.refreshing, onRefresh) {
                ScreenColumn(padding) {
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    TripDetails(
                        room = state.content.room,
                        uid = uid,
                        state = state,
                        onOpenMap = onOpenMap,
                        onStopSharing = onStopSharing,
                        onCopied = snackbar,
                    )
                }
            }
        }
    }
}

@Composable
private fun CloseTripMenu(
    isOwner: Boolean,
    enabled: Boolean,
    onLeave: () -> Unit,
    onEndTrip: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val action = if (isOwner) R.string.room_end else R.string.room_leave

    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.menu_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(action), color = MaterialTheme.colorScheme.error) },
                onClick = {
                    open = false
                    confirming = true
                },
                enabled = enabled,
            )
        }
    }
    if (confirming) {
        ConfirmDialog(
            title = action,
            body = stringResource(
                if (isOwner) R.string.room_end_confirm else R.string.room_leave_confirm,
            ),
            onConfirm = {
                confirming = false
                if (isOwner) onEndTrip() else onLeave()
            },
            onDismiss = { confirming = false },
            destructive = true,
        )
    }
}

@Composable
private fun TripDetails(
    room: Room,
    uid: String,
    state: TripUiState,
    onOpenMap: () -> Unit,
    onStopSharing: () -> Unit,
    onCopied: SnackbarHostState,
) {
    if (!state.online) WarningBanner(stringResource(R.string.offline_trips))
    room.destination?.let { DestinationSummary(it) }
    Button(onClick = onOpenMap, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.map_open))
    }
    if (state.sharingCode != null) {
        SharingBanner(state.sharingName, onStopSharing)
    } else {
        Text(
            text = stringResource(R.string.not_sharing_here),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Section(R.string.members_title) {
        room.members.forEach { member ->
            MemberRow(member, isOwner = member.uid == room.ownerUid, isMe = member.uid == uid)
        }
    }
    InviteSection(room, onCopied)
}

@Composable
private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(title)
            content()
        }
    }
}

@Composable
private fun DestinationSummary(destination: Destination) {
    val context = LocalContext.current
    Section(R.string.destination_title) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = destination.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            val label = stringResource(R.string.destination_go_to, destination.name)
            FilledTonalButton(
                onClick = {
                    navigateTo(context, destination.lat, destination.lng, destination.name)
                },
                modifier = Modifier.semantics { contentDescription = label },
            ) {
                Text(stringResource(R.string.destination_go))
            }
        }
    }
}

@Composable
private fun MemberRow(member: RoomMember, isOwner: Boolean, isMe: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Read as one item.
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member.name, member.color)
        Column(Modifier.weight(1f)) {
            Text(if (isMe) stringResource(R.string.map_member_you, member.name) else member.name)
            Text(
                text = stringResource(
                    if (member.sharing) R.string.member_sharing else R.string.map_not_sharing,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isOwner) Tag(stringResource(R.string.room_owner))
    }
}

@Composable
private fun InviteSection(room: Room, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val codeLabel = stringResource(R.string.room_code_label)
    val copied = stringResource(R.string.code_copied)
    var showingQr by rememberSaveable { mutableStateOf(false) }
    // Empty when the build has no google-services.json.
    val link = BuildConfig.JOIN_HOST.takeIf { it.isNotEmpty() }
        ?.let { "https://$it/join/${room.code}" }

    Section(R.string.room_invite) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(
                    text = room.code,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = {
                    copyText(context, codeLabel, room.code)
                    // Newer versions of Android confirm a copy themselves.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        scope.launch {
                            snackbar.showSnackbar(copied)
                        }
                    }
                },
            ) {
                Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.code_copy))
            }
        }
        OutlinedButton(
            onClick = { share(context, room, link) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.ic_share), null, Modifier.padding(end = Spacing.s))
            Text(stringResource(R.string.room_share))
        }
        if (link != null) {
            TextButton(onClick = { showingQr = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.room_show_qr))
            }
        }
    }

    if (showingQr && link != null) {
        AlertDialog(
            onDismissRequest = { showingQr = false },
            title = { Text(stringResource(R.string.room_qr_title)) },
            text = { QrCode(link, Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { showingQr = false }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

private fun share(context: Context, room: Room, link: String?) {
    val message = listOfNotNull(
        context.getString(R.string.share_message, room.name),
        room.code,
        link,
    ).joinToString("\n")
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, message)
    context.startActivity(Intent.createChooser(send, null))
}

@Composable
private fun PreviewTrip(content: TripUpdate, online: Boolean = true) = TripSyncTheme {
    TripScreen(
        TripUiState(content, online = online), "MANGO-TIGER-RIVER", "me",
        {}, {}, {}, {}, {}, {}, {}, {}, {},
    )
}

@ScreenPreviews
@Composable
internal fun TripPreview() = PreviewTrip(
    TripUpdate.Active(
        Room(
            code = "MANGO-TIGER-RIVER",
            name = "Goa trip",
            ownerUid = "me",
            members = listOf(
                RoomMember("me", "Asha", "#7B1FA2", 0, sharing = true),
                RoomMember("ravi", "Ravi", "#F57C00", 1, sharing = false),
            ),
            destination = Destination(15.55, 73.75, "Baga Beach", "me", 0),
        ),
    ),
)

@ScreenPreviews
@Composable
internal fun TripEndedPreview() = PreviewTrip(TripUpdate.Ended)

@ScreenPreviews
@Composable
internal fun TripUnavailablePreview() = PreviewTrip(TripUpdate.Unavailable, online = false)
