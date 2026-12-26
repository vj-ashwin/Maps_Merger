package com.vjashwin.tripsync.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.vjashwin.tripsync.BuildConfig
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.ui.DestinationUiState
import com.vjashwin.tripsync.util.distanceMetres
import com.vjashwin.tripsync.map.DownloadState
import com.vjashwin.tripsync.map.MapPin
import com.vjashwin.tripsync.map.OfflineAreas
import com.vjashwin.tripsync.map.TripMap
import com.vjashwin.tripsync.map.TripMapState
import com.vjashwin.tripsync.ui.MapContent
import com.vjashwin.tripsync.ui.components.SharingPermissionFlow
import com.vjashwin.tripsync.ui.components.SmsLocationDialog
import com.vjashwin.tripsync.ui.components.openInMaps
import com.vjashwin.tripsync.util.TrackingThresholds
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MS = 15_000L

@Composable
fun MapScreen(
    content: MapContent,
    uid: String,
    online: Boolean,
    destinationState: DestinationUiState,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSetDestination: (Place) -> Unit,
    onClearDestination: () -> Unit,
    sharingHere: Boolean,
    /** Name of another trip that is receiving the location, if any. */
    sharingElsewhere: String?,
    onStartSharing: () -> Boolean,
    onStopSharing: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    when (content) {
        MapContent.Loading -> Centered {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.map_loading))
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        }

        MapContent.Failed -> Centered {
            Text(stringResource(R.string.map_failed))
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        }

        is MapContent.Ready -> LiveMap(
            content,
            uid,
            online,
            destinationState,
            onSearch,
            onClearSearch,
            onSetDestination,
            onClearDestination,
            sharingHere,
            sharingElsewhere,
            onStartSharing,
            onStopSharing,
            onBack,
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun LiveMap(
    content: MapContent.Ready,
    uid: String,
    online: Boolean,
    destinationState: DestinationUiState,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSetDestination: (Place) -> Unit,
    onClearDestination: () -> Unit,
    sharingHere: Boolean,
    sharingElsewhere: String?,
    onStartSharing: () -> Boolean,
    onStopSharing: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val mapState = remember { TripMapState() }
    var satellite by rememberSaveable { mutableStateOf(false) }
    var google by rememberSaveable { mutableStateOf(false) }
    var askingPermission by rememberSaveable { mutableStateOf(false) }
    var startFailed by rememberSaveable { mutableStateOf(false) }
    var sendingSms by rememberSaveable { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }
    var fitRequest by remember { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var dropped by rememberSaveable { mutableStateOf<Pair<Double, Double>?>(null) }
    val destination = content.room.destination
    val isOwner = content.room.ownerUid == uid
    // Keeps "last seen" moving while nothing new arrives.
    val now by produceState(System.currentTimeMillis(), content) {
        while (true) {
            value = System.currentTimeMillis()
            delay(CLOCK_TICK_MS)
        }
    }

    val memberPins = content.room.members.mapNotNull { member ->
        val position = content.locations[member.uid] ?: return@mapNotNull null
        MapPin(
            id = member.uid,
            lat = position.lat,
            lng = position.lng,
            name = member.name,
            color = member.color,
            detail = lastSeen(context, position, now),
            stale = now - position.ts > TrackingThresholds.STALE_MS,
        )
    }
    val pins = memberPins + listOfNotNull(
        destination?.let {
            MapPin("destination", it.lat, it.lng, it.name, "#B3261E", "", false, flag = true)
        },
    )
    fun metresToGo(memberUid: String): Double? {
        val to = destination ?: return null
        val from = content.locations[memberUid] ?: return null
        return distanceMetres(from.lat, from.lng, to.lat, to.lng)
    }

    Column(Modifier.fillMaxSize()) {
        if (!online) {
            val newest = content.locations.filterKeys { it != uid }.values.maxOfOrNull { it.ts }
            Text(
                text = if (newest == null) {
                    stringResource(R.string.no_signal)
                } else {
                    stringResource(
                        R.string.no_signal_positions,
                        ((now - newest) / 60_000).coerceAtLeast(0).toInt(),
                    )
                },
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            TripMap(
                pins = pins,
                fitRequest = fitRequest,
                satellite = satellite,
                google = google,
                state = mapState,
                onLongPress = { lat, lng -> if (isOwner) dropped = lat to lng },
                modifier = Modifier.fillMaxSize(),
            )
            if (BuildConfig.HAS_GOOGLE_MAPS) {
                FilterChip(
                    selected = google,
                    onClick = { google = !google },
                    label = { Text(stringResource(R.string.google_map)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                )
            }
            FilterChip(
                selected = satellite,
                onClick = { satellite = !satellite },
                label = { Text(stringResource(R.string.satellite)) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            DestinationCard(
                destination = destination,
                isOwner = isOwner,
                mine = content.locations[uid],
                state = destinationState,
                onSearch = {
                    onClearSearch()
                    searching = true
                },
                onPaste = { dropped = it },
                onRemove = onClearDestination,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.share_location), Modifier.weight(1f))
                Switch(
                    checked = sharingHere,
                    onCheckedChange = { on ->
                        startFailed = false
                        if (on) askingPermission = true else onStopSharing()
                    },
                )
            }
            if (sharingElsewhere != null) {
                Text(
                    text = stringResource(R.string.sharing_elsewhere, sharingElsewhere),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (startFailed) {
                Text(
                    text = stringResource(R.string.share_failed),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Column(
                Modifier
                    .heightIn(max = 120.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Closest to the destination first; unknown positions last.
                content.room.members
                    .sortedBy { metresToGo(it.uid) ?: Double.MAX_VALUE }
                    .forEach { member ->
                    val position = content.locations[member.uid]
                    Row(
                        modifier = Modifier.heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(Color(member.color.toColorInt()), CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (member.uid == uid) {
                                    stringResource(R.string.map_member_you, member.name)
                                } else {
                                    member.name
                                },
                            )
                            metresToGo(member.uid)?.let { metres ->
                                Text(
                                    text = if (metres <= TrackingThresholds.ARRIVED_METRES) {
                                        stringResource(R.string.arrived)
                                    } else {
                                        stringResource(R.string.to_go, formatDistance(metres))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Text(
                            text = when {
                                position != null -> lastSeen(context, position, now)
                                member.sharing -> stringResource(R.string.map_waiting)
                                else -> stringResource(R.string.map_not_sharing)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (position != null && member.uid != uid) {
                            TextButton(
                                onClick = {
                                    openInMaps(context, position.lat, position.lng, member.name)
                                },
                            ) {
                                Text(stringResource(R.string.google_maps))
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton(onClick = { fitRequest++ }, enabled = pins.isNotEmpty()) {
                    Text(stringResource(R.string.map_fit))
                }
                // Google's map cannot be saved, so this belongs to the free map only.
                TextButton(onClick = { saving = true }, enabled = !google) {
                    Text(stringResource(R.string.offline_button))
                }
                TextButton(onClick = { sendingSms = true }) {
                    Text(stringResource(R.string.sms_button))
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                TextButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                        )
                    },
                ) {
                    Text(stringResource(R.string.battery_button))
                }
            }
        }
    }

    if (askingPermission) {
        SharingPermissionFlow(
            onReady = {
                askingPermission = false
                startFailed = !onStartSharing()
            },
            onCancel = { askingPermission = false },
        )
    }
    if (searching) {
        PlaceSearchDialog(
            state = destinationState,
            onSearch = onSearch,
            onPick = {
                searching = false
                onSetDestination(it)
            },
            onClose = { searching = false },
        )
    }
    dropped?.let { (lat, lng) ->
        DroppedPinDialog(
            lat = lat,
            lng = lng,
            onSave = {
                dropped = null
                onSetDestination(Place(it, lat, lng))
            },
            onClose = { dropped = null },
        )
    }
    if (sendingSms) SmsLocationDialog(onClose = { sendingSms = false })
    if (saving) {
        OfflineDialog(mapState, onClose = { saving = false })
    }
}

@Composable
private fun OfflineDialog(mapState: TripMapState, onClose: () -> Unit) {
    val context = LocalContext.current
    val download by OfflineAreas.state.collectAsState()
    val running = download is DownloadState.Running
    fun close() {
        OfflineAreas.dismiss()
        onClose()
    }

    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.offline_title)) },
        text = {
            Column {
                Text(
                    when (val state = download) {
                        DownloadState.Idle -> stringResource(R.string.offline_body)
                        is DownloadState.Running -> stringResource(
                            if (state.waiting) R.string.offline_waiting
                            else R.string.offline_running,
                            state.percent,
                        )
                        is DownloadState.Done ->
                            stringResource(R.string.offline_done, state.megabytes)
                        DownloadState.TooLarge -> stringResource(R.string.offline_too_large)
                        DownloadState.Failed -> stringResource(R.string.offline_failed)
                        DownloadState.Deleted -> stringResource(R.string.offline_deleted)
                    },
                )
                if (!running) {
                    TextButton(onClick = { OfflineAreas.deleteAll(context) }) {
                        Text(stringResource(R.string.offline_delete))
                    }
                }
            }
        },
        confirmButton = {
            if (running) {
                TextButton(onClick = OfflineAreas::cancel) {
                    Text(stringResource(R.string.offline_stop))
                }
            } else {
                TextButton(
                    onClick = {
                        mapState.visibleArea()?.let { OfflineAreas.download(context, it) }
                    },
                ) {
                    Text(stringResource(R.string.offline_save))
                }
            }
        },
        dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.close)) } },
    )
}

private fun lastSeen(context: Context, location: MemberLocation, now: Long): String {
    val minutes = ((now - location.ts) / 60_000).coerceAtLeast(0).toInt()
    return when {
        minutes < 1 -> context.getString(R.string.seen_now)
        minutes < 60 -> context.getString(R.string.seen_minutes, minutes)
        else -> context.getString(R.string.seen_hours, minutes / 60)
    }
}
