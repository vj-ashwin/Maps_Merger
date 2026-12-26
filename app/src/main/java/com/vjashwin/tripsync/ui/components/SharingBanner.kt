package com.vjashwin.tripsync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.ui.theme.Spacing

/** Who gets this phone's location, with a way to stop. [onOpenMap] is optional. */
@Composable
fun SharingBanner(tripName: String, onStop: () -> Unit, onOpenMap: (() -> Unit)? = null) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = Spacing.m, top = Spacing.m, end = Spacing.s)) {
            Text(
                text = stringResource(R.string.sharing_with, tripName),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onStop) { Text(stringResource(R.string.sharing_stop)) }
                if (onOpenMap != null) {
                    TextButton(onClick = onOpenMap) { Text(stringResource(R.string.map_open)) }
                }
            }
        }
    }
}
