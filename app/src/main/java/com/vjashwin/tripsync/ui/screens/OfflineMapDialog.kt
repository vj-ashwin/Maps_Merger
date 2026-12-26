package com.vjashwin.tripsync.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.map.DownloadState
import com.vjashwin.tripsync.map.OfflineAreas
import com.vjashwin.tripsync.map.TripMapState

/** Saves the Standard map for the area on screen, whichever type is showing. */
@Composable
fun OfflineMapDialog(mapState: TripMapState, onClose: () -> Unit) {
    val context = LocalContext.current
    val download by OfflineAreas.state.collectAsStateWithLifecycle()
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
                    text = when (val state = download) {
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
                    // Progress would be read out far too often.
                    modifier = if (running) {
                        Modifier
                    } else {
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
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
