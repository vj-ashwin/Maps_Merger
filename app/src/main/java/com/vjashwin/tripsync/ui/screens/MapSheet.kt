package com.vjashwin.tripsync.ui.screens

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.ui.MAX_PLACE_NAME
import com.vjashwin.tripsync.ui.MapMember
import com.vjashwin.tripsync.ui.MapTrip
import com.vjashwin.tripsync.ui.MapUiState
import com.vjashwin.tripsync.ui.Sharing
import com.vjashwin.tripsync.ui.components.MemberAvatar
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.components.SectionTitle
import com.vjashwin.tripsync.ui.components.navigateTo
import com.vjashwin.tripsync.ui.components.openInMaps
import com.vjashwin.tripsync.ui.components.openSettings
import com.vjashwin.tripsync.ui.theme.Spacing
import com.vjashwin.tripsync.ui.theme.TripSyncTheme
import com.vjashwin.tripsync.util.formatDistance

/**
 * The controls below or beside the map. The first part stays visible while the sheet is
 * collapsed; [onHeaderHeight] reports its height in pixels.
 */
@Composable
fun MapSheet(
    trip: MapTrip,
    state: MapUiState,
    actions: MapActions,
    onShare: (Boolean) -> Unit,
    onSetDestination: () -> Unit,
    onOfflineMap: () -> Unit,
    onSms: () -> Unit,
    onHeaderHeight: (Int) -> Unit,
) {
    val context = LocalContext.current
    val selected = trip.members.firstOrNull { it.uid == state.selectedUid }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
    ) {
        Column(
            Modifier
                .onSizeChanged { onHeaderHeight(it.height) }
                .padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.s),
        ) {
            when {
                state.candidate != null -> CandidateDetail(state.candidate, state.saving, actions)
                selected != null -> MemberDetail(selected, onClose = { actions.onSelect(null) })
                else -> {
                    DestinationRow(trip, state.saving, onSetDestination)
                    ShareRow(state, onShare)
                }
            }
        }
        HorizontalDivider()
        SectionTitle(R.string.members_title, Modifier.padding(Spacing.m, 12.dp, Spacing.m, 4.dp))
        trip.members.forEach { MemberRow(it, onClick = { actions.onSelect(it.uid) }) }
        HorizontalDivider(Modifier.padding(top = Spacing.s))
        SectionTitle(R.string.map_tools, Modifier.padding(Spacing.m, 12.dp, Spacing.m, 4.dp))
        ToolRow(R.drawable.ic_download, R.string.offline_button, onOfflineMap)
        ToolRow(R.drawable.ic_sms, R.string.sms_title, onSms)
        ToolRow(R.drawable.ic_battery, R.string.battery_button) {
            openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }
}

@Composable
private fun DestinationRow(trip: MapTrip, saving: Boolean, onSetDestination: () -> Unit) {
    val context = LocalContext.current
    val destination = trip.destination
    Row(
        modifier = Modifier.heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = destination?.name ?: stringResource(
                    if (trip.isOwner) R.string.destination_none_yet else R.string.destination_none,
                ),
                style = if (destination == null) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.titleSmall
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (destination != null) {
                Text(
                    text = trip.metresToGo
                        ?.let { stringResource(R.string.from_you, formatDistance(it)) }
                        ?: stringResource(R.string.destination_no_position),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trip.isOwner) {
            TextButton(onClick = onSetDestination, enabled = !saving) {
                Text(
                    stringResource(
                        if (destination == null) R.string.destination_set
                        else R.string.destination_change,
                    ),
                )
            }
        }
        if (destination != null) {
            val label = stringResource(R.string.destination_go_to, destination.name)
            Button(
                onClick = {
                    navigateTo(context, destination.lat, destination.lng, destination.name)
                },
                modifier = Modifier.semantics { contentDescription = label },
            ) {
                Text(stringResource(R.string.destination_go))
            }
        }
    }
    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun ShareRow(state: MapUiState, onShare: (Boolean) -> Unit) {
    val on = state.sharing == Sharing.ON || state.sharing == Sharing.STARTING
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onShare)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.share_location))
            val elsewhere = state.sharingElsewhere
            val note = when {
                state.sharing == Sharing.STARTING -> stringResource(R.string.sharing_starting)
                state.sharing == Sharing.FAILED -> stringResource(R.string.share_failed)
                elsewhere != null -> stringResource(R.string.sharing_elsewhere, elsewhere)
                else -> null
            }
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.sharing == Sharing.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        // The whole row is the control.
        Switch(checked = on, onCheckedChange = null)
    }
}

/** The owner checks the marked spot on the map and names it. */
@Composable
private fun CandidateDetail(place: Place, saving: Boolean, actions: MapActions) {
    var name by rememberSaveable(place) { mutableStateOf(place.title.take(MAX_PLACE_NAME)) }
    val canSave = name.isNotBlank() && !saving

    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(MAX_PLACE_NAME) },
        label = { Text(stringResource(R.string.destination_name_label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (canSave) actions.onSaveCandidate(name) }),
        modifier = Modifier.fillMaxWidth(),
    )
    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
    Row(
        modifier = Modifier.padding(top = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = actions.onDropCandidate, enabled = !saving) {
            Text(stringResource(R.string.cancel))
        }
        Button(
            onClick = { actions.onSaveCandidate(name) },
            enabled = canSave,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.destination_set_here))
        }
    }
}

@Composable
private fun MemberDetail(member: MapMember, onClose: () -> Unit) {
    val context = LocalContext.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member.name, member.color, size = 48.dp)
        Column(Modifier.weight(1f)) {
            Text(
                text = displayName(member),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            // The battery level is as old as the position, so they are shown together.
            Text(
                text = listOfNotNull(
                    lastSeen(member),
                    member.battery?.let { stringResource(R.string.battery_level, it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            val distances = listOfNotNull(
                member.metresFromMe?.let { stringResource(R.string.from_you, formatDistance(it)) },
                progress(member),
            )
            if (distances.isNotEmpty()) {
                Text(
                    text = distances.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close))
        }
    }
    if (member.point != null) {
        val label = stringResource(R.string.member_in_maps, member.name)
        OutlinedButton(
            onClick = { openInMaps(context, member.point.lat, member.point.lng, member.name) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label },
        ) {
            Text(stringResource(R.string.open_in_google_maps))
        }
    }
}

@Composable
private fun MemberRow(member: MapMember, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member.name, member.color, size = 36.dp)
        Column(Modifier.weight(1f)) {
            Text(displayName(member))
            Text(
                text = listOfNotNull(progress(member), lastSeen(member)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun displayName(member: MapMember): String =
    if (member.isMe) stringResource(R.string.map_member_you, member.name) else member.name

@Composable
private fun progress(member: MapMember): String? = when {
    member.arrived -> stringResource(R.string.arrived)
    else -> member.metresToGo?.let { stringResource(R.string.to_go, formatDistance(it)) }
}

@Composable
private fun lastSeen(member: MapMember): String = when {
    member.point == null ->
        stringResource(if (member.sharing) R.string.map_waiting else R.string.map_not_sharing)
    member.minutesAgo < 1 -> stringResource(R.string.seen_now)
    member.minutesAgo < 60 -> stringResource(R.string.seen_minutes, member.minutesAgo)
    else -> stringResource(R.string.seen_hours, member.minutesAgo / 60)
}

@Composable
private fun ToolRow(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(label))
    }
}

private val previewTrip = MapTrip(
    name = "Goa trip",
    isOwner = true,
    destination = Destination(15.55, 73.75, "Baga Beach", "me", 0),
    me = GeoPoint(15.5, 73.8),
    metresToGo = 4_200.0,
    members = listOf(
        MapMember(
            uid = "ravi", name = "Ravi", color = "#F57C00", isMe = false, sharing = true,
            point = GeoPoint(15.55, 73.75), minutesAgo = 12, stale = true, battery = 12,
            metresToGo = 40.0, metresFromMe = 4_200.0,
        ),
        MapMember(
            uid = "me", name = "Asha", color = "#7B1FA2", isMe = true, sharing = true,
            point = GeoPoint(15.5, 73.8), metresToGo = 4_200.0,
        ),
        MapMember("meera", "Meera", "#5D4037", isMe = false, sharing = false),
    ),
)

@Composable
private fun PreviewSheet(state: MapUiState) = TripSyncTheme {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        MapSheet(previewTrip, state, MapActions(), {}, {}, {}, {}, {})
    }
}

@ScreenPreviews
@Composable
internal fun MapSheetPreview() = PreviewSheet(MapUiState(sharing = Sharing.FAILED))

@ScreenPreviews
@Composable
internal fun MapSheetMemberPreview() = PreviewSheet(MapUiState(selectedUid = "ravi"))

@ScreenPreviews
@Composable
internal fun MapSheetCandidatePreview() =
    PreviewSheet(MapUiState(candidate = Place("Ooty Lake, Ooty, Tamil Nadu", 11.4, 76.7)))
