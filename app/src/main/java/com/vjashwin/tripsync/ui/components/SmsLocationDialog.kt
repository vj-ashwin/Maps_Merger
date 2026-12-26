package com.vjashwin.tripsync.ui.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.location.currentLocation
import com.vjashwin.tripsync.data.location.hasPreciseLocation
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Asks first, every time, then only opens the SMS app with the text filled in: the user picks
 * who gets it and presses send. The app has no SMS permission.
 */
@Composable
fun SmsLocationDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var allowed by remember { mutableStateOf(context.hasPreciseLocation()) }
    var finding by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var noSmsApp by remember { mutableStateOf(false) }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { allowed = context.hasPreciseLocation() }

    LaunchedEffect(allowed) {
        if (!allowed) return@LaunchedEffect
        finding = true
        message = currentLocation(context)?.let {
            resources.getString(
                R.string.sms_body,
                String.format(Locale.US, "%.5f,%.5f", it.latitude, it.longitude),
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.time)),
            )
        }
        finding = false
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.sms_title)) },
        text = {
            Text(
                when {
                    noSmsApp -> stringResource(R.string.sms_no_app)
                    !allowed -> stringResource(R.string.sms_needs_location)
                    finding -> stringResource(R.string.sms_finding)
                    else -> message ?: stringResource(R.string.sms_no_location)
                },
            )
        },
        confirmButton = {
            val text = message
            if (!allowed) {
                TextButton(
                    onClick = {
                        permissions.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                ) {
                    Text(stringResource(R.string.continue_label))
                }
            } else if (text != null && !noSmsApp) {
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
                                    .putExtra("sms_body", text),
                            )
                            onClose()
                        } catch (e: ActivityNotFoundException) {
                            noSmsApp = true
                        }
                    },
                ) {
                    Text(stringResource(R.string.sms_open))
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
