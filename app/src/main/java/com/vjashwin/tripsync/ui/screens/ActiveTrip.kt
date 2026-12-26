package com.vjashwin.tripsync.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.vjashwin.tripsync.BuildConfig
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.ui.components.QrCode
import com.vjashwin.tripsync.ui.components.navigateTo

@Composable
fun ActiveTrip(
    room: Room,
    uid: String,
    busy: Boolean,
    onOpenMap: (String) -> Unit,
    onLeave: (Room) -> Unit,
    onEndTrip: (Room) -> Unit,
) {
    val isOwner = room.ownerUid == uid
    var confirming by rememberSaveable { mutableStateOf(false) }
    var showingQr by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // Empty when the build has no google-services.json.
    val link = BuildConfig.JOIN_HOST.takeIf { it.isNotEmpty() }
        ?.let { "https://$it/join/${room.code}" }

    Text(text = room.name, style = MaterialTheme.typography.headlineSmall)
    room.destination?.let { destination ->
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.destination_label, destination.name),
            textAlign = TextAlign.Center,
        )
        OutlinedButton(
            onClick = {
                navigateTo(context, destination.lat, destination.lng, destination.name)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.destination_open))
        }
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = { onOpenMap(room.code) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.map_open))
    }
    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.room_code_share),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SelectionContainer {
        Text(
            text = room.code,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.height(8.dp))
    Button(onClick = { share(context, room, link) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.room_share))
    }
    if (link != null) {
        OutlinedButton(onClick = { showingQr = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.room_show_qr))
        }
    }
    Spacer(Modifier.height(24.dp))
    room.members.forEach { MemberRow(it, isOwner = it.uid == room.ownerUid, isMe = it.uid == uid) }
    Spacer(Modifier.height(24.dp))
    TextButton(onClick = { confirming = true }, enabled = !busy) {
        Text(stringResource(if (isOwner) R.string.room_end else R.string.room_leave))
    }

    if (confirming) {
        ConfirmDialog(
            title = if (isOwner) R.string.room_end else R.string.room_leave,
            body = stringResource(
                if (isOwner) R.string.room_end_confirm else R.string.room_leave_confirm,
            ),
            onConfirm = {
                confirming = false
                if (isOwner) onEndTrip(room) else onLeave(room)
            },
            onDismiss = { confirming = false },
        )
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
private fun MemberRow(member: RoomMember, isOwner: Boolean, isMe: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .background(Color(member.color.toColorInt()), CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Text(text = member.name, modifier = Modifier.weight(1f))
        val tags = listOfNotNull(
            if (isMe) stringResource(R.string.room_you) else null,
            if (isOwner) stringResource(R.string.room_owner) else null,
        )
        Text(
            text = tags.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
