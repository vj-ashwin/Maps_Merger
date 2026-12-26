package com.vjashwin.tripsync.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.location.currentLocation
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.ui.DestinationUiState
import com.vjashwin.tripsync.ui.components.findInMaps
import com.vjashwin.tripsync.ui.components.navigateTo
import com.vjashwin.tripsync.util.distanceMetres
import com.vjashwin.tripsync.util.parseCoordinates
import java.util.Locale

private const val MAX_PLACE_NAME = 120

fun formatDistance(metres: Double): String =
    if (metres < 1_000) "${metres.toInt()} m"
    else String.format(Locale.getDefault(), "%.1f km", metres / 1_000)

/** The destination card. Only the owner gets the controls to change it. */
@Composable
fun DestinationCard(
    destination: Destination?,
    isOwner: Boolean,
    mine: MemberLocation?,
    state: DestinationUiState,
    onSearch: () -> Unit,
    onPaste: (Pair<Double, Double>) -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var removing by rememberSaveable { mutableStateOf(false) }
    var pasteFailed by rememberSaveable { mutableStateOf(false) }
    // Without sharing there is no stored position, so take one fix, if already permitted.
    val fix by produceState<Pair<Double, Double>?>(null, destination != null, mine == null) {
        val allowed = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (destination != null && mine == null && allowed) {
            value = currentLocation(context)?.let { it.latitude to it.longitude }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (destination == null) {
            Text(
                text = stringResource(
                    if (isOwner) R.string.destination_none_owner else R.string.destination_none,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val from = mine?.let { it.lat to it.lng } ?: fix
            Text(
                text = destination.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = from?.let {
                    val metres =
                        distanceMetres(it.first, it.second, destination.lat, destination.lng)
                    stringResource(R.string.destination_from_you, formatDistance(metres))
                } ?: stringResource(R.string.destination_no_position),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = {
                    navigateTo(context, destination.lat, destination.lng, destination.name)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.destination_open))
            }
        }
        state.message?.let {
            Text(text = stringResource(it), color = MaterialTheme.colorScheme.error)
        }
        if (isOwner) {
            Row {
                TextButton(onClick = onSearch, enabled = !state.saving) {
                    Text(stringResource(R.string.destination_search))
                }
                if (destination != null) {
                    TextButton(onClick = { removing = true }, enabled = !state.saving) {
                        Text(stringResource(R.string.destination_remove))
                    }
                }
                if (state.saving) CircularProgressIndicator()
            }
            Row {
                TextButton(onClick = { findInMaps(context) }) {
                    Text(stringResource(R.string.destination_find))
                }
                TextButton(
                    onClick = {
                        // The clipboard is read only on this tap.
                        val clip = context.getSystemService(ClipboardManager::class.java)
                        val text = clip?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        val spot = parseCoordinates(text)
                        pasteFailed = spot == null
                        spot?.let(onPaste)
                    },
                    enabled = !state.saving,
                ) {
                    Text(stringResource(R.string.destination_paste))
                }
            }
            if (pasteFailed) {
                Text(
                    text = stringResource(R.string.destination_paste_invalid),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (removing) {
        ConfirmDialog(
            title = R.string.destination_remove,
            body = stringResource(R.string.destination_remove_confirm),
            onConfirm = {
                removing = false
                onRemove()
            },
            onDismiss = { removing = false },
        )
    }
}

/** Searches only when submitted, as the search service requires. */
@Composable
fun PlaceSearchDialog(
    state: DestinationUiState,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val submit = { if (query.isNotBlank() && !state.searching) onSearch(query) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.destination_search)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(MAX_PLACE_NAME) },
                    label = { Text(stringResource(R.string.search_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    state.searching -> CircularProgressIndicator()
                    state.searchMessage != null -> Text(stringResource(state.searchMessage))
                }
                Column(
                    Modifier
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    state.results.forEach { place ->
                        TextButton(onClick = { onPick(place) }) {
                            Text(place.name, Modifier.fillMaxWidth())
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.search_attribution),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = query.isNotBlank() && !state.searching) {
                Text(stringResource(R.string.search))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** Confirms a long-pressed spot and lets the owner name it. */
@Composable
fun DroppedPinDialog(
    lat: Double,
    lng: Double,
    onSave: (String) -> Unit,
    onClose: () -> Unit,
) {
    val default = stringResource(R.string.destination_default_name)
    var name by rememberSaveable { mutableStateOf(default) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.destination_set)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_PLACE_NAME) },
                    label = { Text(stringResource(R.string.destination_name_label)) },
                    singleLine = true,
                )
                Text(
                    text = String.format(Locale.US, "%.5f, %.5f", lat, lng),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.destination_set))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
