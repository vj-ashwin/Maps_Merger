package com.vjashwin.tripsync.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.ui.components.AppScreen
import com.vjashwin.tripsync.ui.components.ScreenColumn
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.theme.TripSyncTheme

private const val MAX_ROOM_NAME = 60

@Composable
fun CreateTripScreen(
    busy: Boolean,
    @StringRes error: Int?,
    onCreate: (String) -> Unit,
    onInputChanged: () -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val canCreate = name.isNotBlank() && !busy

    AppScreen(title = stringResource(R.string.room_create), onBack = onBack) { padding ->
        ScreenColumn(padding) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(MAX_ROOM_NAME)
                    onInputChanged()
                },
                label = { Text(stringResource(R.string.room_name_label)) },
                supportingText = error?.let { { Text(stringResource(it)) } },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (canCreate) onCreate(name) }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                onClick = { onCreate(name) },
                enabled = canCreate,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.room_create))
            }
        }
    }
}

@ScreenPreviews
@Composable
internal fun CreateTripPreview() = TripSyncTheme {
    CreateTripScreen(busy = false, error = R.string.room_create_failed, {}, {}, {})
}
