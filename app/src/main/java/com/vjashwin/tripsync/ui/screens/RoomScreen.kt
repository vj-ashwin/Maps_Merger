package com.vjashwin.tripsync.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.data.model.RoomMember
import com.vjashwin.tripsync.data.rooms.RoomCodes
import com.vjashwin.tripsync.ui.RoomContent
import com.vjashwin.tripsync.ui.RoomUiState

private const val MAX_ROOM_NAME = 60

@Composable
fun RoomScreen(
    state: RoomUiState,
    uid: String,
    onCreate: (String) -> Unit,
    onJoin: (String) -> Unit,
    onLeave: (Room) -> Unit,
    onEndTrip: (Room) -> Unit,
    onRetry: () -> Unit,
    onForget: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.message?.let {
            Text(text = stringResource(it), color = MaterialTheme.colorScheme.error)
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

            RoomContent.NoRoom -> NoRoom(state.busy, onCreate, onJoin)

            RoomContent.LoadFailed -> {
                Text(stringResource(R.string.room_load_failed))
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                TextButton(onClick = onForget) { Text(stringResource(R.string.room_forget)) }
            }

            is RoomContent.InRoom -> InRoom(content.room, uid, state.busy, onLeave, onEndTrip)
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
    }
}

@Composable
private fun NoRoom(busy: Boolean, onCreate: (String) -> Unit, onJoin: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }

    Text(
        text = stringResource(R.string.room_empty_title),
        style = MaterialTheme.typography.titleLarge,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.room_empty_body),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(24.dp))
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(MAX_ROOM_NAME) },
        label = { Text(stringResource(R.string.room_name_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = { onCreate(name) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.room_create))
    }
    Spacer(Modifier.height(32.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { code = RoomCodes.normalise(it) },
        label = { Text(stringResource(R.string.room_code_label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { onJoin(code) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.room_join))
    }
}

@Composable
private fun InRoom(
    room: Room,
    uid: String,
    busy: Boolean,
    onLeave: (Room) -> Unit,
    onEndTrip: (Room) -> Unit,
) {
    val isOwner = room.ownerUid == uid
    var confirming by rememberSaveable { mutableStateOf(false) }

    Text(text = room.name, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.room_code_share),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SelectionContainer {
        Text(
            text = room.code,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Spacer(Modifier.height(24.dp))
    room.members.forEach { MemberRow(it, isOwner = it.uid == room.ownerUid, isMe = it.uid == uid) }
    Spacer(Modifier.height(24.dp))
    OutlinedButton(
        onClick = { confirming = true },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(if (isOwner) R.string.room_end else R.string.room_leave))
    }

    if (confirming) {
        ConfirmDialog(
            title = if (isOwner) R.string.room_end else R.string.room_leave,
            body = if (isOwner) R.string.room_end_confirm else R.string.room_leave_confirm,
            onConfirm = {
                confirming = false
                if (isOwner) onEndTrip(room) else onLeave(room)
            },
            onDismiss = { confirming = false },
        )
    }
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

@Composable
private fun ConfirmDialog(
    @StringRes title: Int,
    @StringRes body: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
