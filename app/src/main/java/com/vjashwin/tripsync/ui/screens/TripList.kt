package com.vjashwin.tripsync.ui.screens

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.RecentTrip

private const val MAX_ROOM_NAME = 60

// Longer than any code. Bigger input is refused rather than cut into a different code.
private const val MAX_CODE_INPUT = 40

/** The user's trips, with buttons to create or join one. */
@Composable
fun TripList(
    trips: List<RecentTrip>,
    sharingCode: String?,
    busy: Boolean,
    parseCode: (String) -> String?,
    onOpen: (String) -> Unit,
    onShowCreate: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }
    var pasteRejected by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    Text(text = stringResource(R.string.room_recent), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(8.dp))
    if (trips.isEmpty()) {
        Text(
            text = stringResource(R.string.room_empty_body),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    trips.forEach { trip ->
        OutlinedButton(
            onClick = { onOpen(trip.code) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val name = trip.name.ifBlank { trip.code }
            Text(
                if (trip.code == sharingCode) {
                    stringResource(R.string.trip_sharing_here, name)
                } else {
                    name
                },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = onShowCreate, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.room_create))
    }
    Spacer(Modifier.height(32.dp))
    OutlinedTextField(
        value = code,
        onValueChange = {
            if (it.length <= MAX_CODE_INPUT) {
                code = it.uppercase()
                pasteRejected = false
            }
        },
        label = { Text(stringResource(R.string.room_code_label)) },
        supportingText = if (pasteRejected) {
            { Text(stringResource(R.string.room_paste_invalid)) }
        } else {
            null
        },
        isError = pasteRejected,
        trailingIcon = {
            TextButton(
                onClick = {
                    // The clipboard is read only on this tap.
                    val clip = context.getSystemService(ClipboardManager::class.java)
                        ?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                    val parsed = clip?.let(parseCode)
                    pasteRejected = parsed == null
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
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { onJoin(code) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.room_join))
    }
}

@Composable
fun CreateTrip(busy: Boolean, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }

    Text(text = stringResource(R.string.room_create), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(16.dp))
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
}
