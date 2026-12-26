@file:OptIn(ExperimentalMaterial3Api::class)

package com.vjashwin.tripsync.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.ui.MAX_PLACE_NAME
import com.vjashwin.tripsync.ui.SearchState
import com.vjashwin.tripsync.ui.components.ConfirmDialog
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.components.SectionTitle
import com.vjashwin.tripsync.ui.components.clipboardText
import com.vjashwin.tripsync.ui.components.findInMaps
import com.vjashwin.tripsync.ui.theme.Spacing
import com.vjashwin.tripsync.ui.theme.TripSyncTheme
import com.vjashwin.tripsync.util.parseCoordinates

/** Every way for the owner to choose or remove the destination. */
@Composable
fun DestinationSheet(
    hasDestination: Boolean,
    search: SearchState,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        DestinationOptions(hasDestination, search, onSearch, onPick, onRemove)
    }
}

@Composable
private fun DestinationOptions(
    hasDestination: Boolean,
    search: SearchState,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var pasteFailed by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val dropped = stringResource(R.string.destination_default_name)

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.destination_set),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        PlaceSearchField(search, onSearch, onPick)
        Text(
            text = stringResource(R.string.destination_long_press),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider()
        SectionTitle(R.string.destination_google_title)
        Text(stringResource(R.string.destination_step_find))
        OutlinedButton(onClick = { findInMaps(context) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.destination_find))
        }
        Text(stringResource(R.string.destination_step_paste))
        OutlinedButton(
            onClick = {
                val spot = parseCoordinates(clipboardText(context).orEmpty())
                pasteFailed = spot == null
                if (spot != null) onPick(Place(dropped, spot.first, spot.second))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.destination_paste))
        }
        if (pasteFailed) {
            Text(
                text = stringResource(R.string.destination_paste_invalid),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        if (hasDestination) {
            HorizontalDivider()
            TextButton(
                onClick = { removing = true },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.destination_remove))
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
            destructive = true,
        )
    }
}

/** Searches only when submitted, as the search service requires. */
@Composable
private fun PlaceSearchField(
    search: SearchState,
    onSearch: (String) -> Unit,
    onPick: (Place) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    val canSearch = query.isNotBlank() && !search.running
    val submit = {
        if (canSearch) {
            keyboard?.hide()
            onSearch(query)
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it.take(MAX_PLACE_NAME) },
        label = { Text(stringResource(R.string.search_label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = submit, enabled = canSearch, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.search))
    }
    if (search.running) LinearProgressIndicator(Modifier.fillMaxWidth())
    search.message?.let {
        Text(
            text = stringResource(it),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    search.results.forEach { place ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPick(place) }
                .heightIn(min = 48.dp)
                .padding(vertical = Spacing.xs),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(place.title, fontWeight = FontWeight.SemiBold)
            if (place.address.isNotEmpty()) {
                Text(
                    text = place.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Text(
        text = stringResource(R.string.search_attribution),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@ScreenPreviews
@Composable
internal fun DestinationSheetPreview() = TripSyncTheme {
    Surface {
        DestinationOptions(
            hasDestination = true,
            search = SearchState(
                results = listOf(Place("Ooty Lake, Ooty, Tamil Nadu, India", 11.4, 76.7)),
            ),
            {}, {}, {},
        )
    }
}
