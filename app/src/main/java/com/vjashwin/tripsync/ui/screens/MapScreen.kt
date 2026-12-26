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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.map.MapPin
import com.vjashwin.tripsync.map.TripMap
import com.vjashwin.tripsync.ui.MapContent
import com.vjashwin.tripsync.ui.components.SharingPermissionFlow
import com.vjashwin.tripsync.util.TrackingThresholds
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MS = 15_000L

@Composable
fun MapScreen(
    content: MapContent,
    uid: String,
    sharingHere: Boolean,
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
        }

        MapContent.Failed -> Centered {
            Text(stringResource(R.string.map_failed))
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        }

        is MapContent.Ready ->
            LiveMap(content, uid, sharingHere, onStartSharing, onStopSharing, onBack)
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
    sharingHere: Boolean,
    onStartSharing: () -> Boolean,
    onStopSharing: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var askingPermission by rememberSaveable { mutableStateOf(false) }
    var startFailed by rememberSaveable { mutableStateOf(false) }
    var fitRequest by remember { mutableIntStateOf(0) }
    // Keeps "last seen" moving while nothing new arrives.
    val now by produceState(System.currentTimeMillis(), content) {
        while (true) {
            value = System.currentTimeMillis()
            delay(CLOCK_TICK_MS)
        }
    }

    val pins = content.room.members.mapNotNull { member ->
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

    Column(Modifier.fillMaxSize()) {
        TripMap(
            pins = pins,
            fitRequest = fitRequest,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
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
            if (startFailed) {
                Text(
                    text = stringResource(R.string.share_failed),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Column(
                Modifier
                    .heightIn(max = 144.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                content.room.members.forEach { member ->
                    val position = content.locations[member.uid]
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(Color(member.color.toColorInt()), CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (member.uid == uid) {
                                stringResource(R.string.map_member_you, member.name)
                            } else {
                                member.name
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = when {
                                position != null -> lastSeen(context, position, now)
                                member.sharing -> stringResource(R.string.map_waiting)
                                else -> stringResource(R.string.map_not_sharing)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                OutlinedButton(onClick = { fitRequest++ }, enabled = pins.isNotEmpty()) {
                    Text(stringResource(R.string.map_fit))
                }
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
}

private fun lastSeen(context: Context, location: MemberLocation, now: Long): String {
    val minutes = ((now - location.ts) / 60_000).coerceAtLeast(0).toInt()
    return when {
        minutes < 1 -> context.getString(R.string.seen_now)
        minutes < 60 -> context.getString(R.string.seen_minutes, minutes)
        else -> context.getString(R.string.seen_hours, minutes / 60)
    }
}
