package com.vjashwin.tripsync.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.vjashwin.tripsync.R

/** In the order Android needs them asked. */
private enum class Step { LOCATION, BACKGROUND, NOTIFICATIONS, BATTERY, GPS_OFF }

private fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.ignoresBatteryOptimisation() =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

/** [skipped] holds the optional steps the user chose to pass over. */
private fun Context.nextStep(skipped: List<Step>): Step? = when {
    !granted(Manifest.permission.ACCESS_FINE_LOCATION) -> Step.LOCATION
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) &&
        Step.BACKGROUND !in skipped -> Step.BACKGROUND
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !granted(Manifest.permission.POST_NOTIFICATIONS) &&
        Step.NOTIFICATIONS !in skipped -> Step.NOTIFICATIONS
    !ignoresBatteryOptimisation() && Step.BATTERY !in skipped -> Step.BATTERY
    !LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java)) ->
        Step.GPS_OFF
    else -> null
}

/**
 * Explains and requests each permission in turn, then calls [onReady]. Show it only while the
 * user is trying to start sharing.
 */
@Composable
fun SharingPermissionFlow(onReady: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var skipped by rememberSaveable { mutableStateOf(listOf<Step>()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // Changes after returning from a system dialog, so the next step is worked out again.
    var checks by rememberSaveable { mutableStateOf(0) }

    fun advance(skip: Step? = null) {
        if (skip != null) skipped = skipped + skip
        refused = false
        checks++
        if (context.nextStep(skipped) == null) onReady()
    }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.all { it }) advance() else refused = true
    }
    val settings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { advance() }

    fun appSettings() = settings.launch(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )

    // Reading checks makes this recompose after each answer.
    val step = checks.let { context.nextStep(skipped) }
    when (step) {
        null -> {
            TextButtonDialog(
                title = R.string.share_location,
                body = R.string.permission_ready,
                confirm = R.string.share_location,
                onConfirm = onReady,
                dismiss = R.string.cancel,
                onDismiss = onCancel,
            )
        }

        Step.LOCATION -> TextButtonDialog(
            title = R.string.permission_location_title,
            body = if (refused) R.string.permission_location_refused
            else R.string.permission_location_body,
            confirm = if (refused) R.string.open_settings else R.string.continue_label,
            onConfirm = {
                if (refused) {
                    refused = false
                    appSettings()
                } else {
                    permissions.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
            dismiss = R.string.cancel,
            onDismiss = onCancel,
        )

        Step.BACKGROUND -> TextButtonDialog(
            title = R.string.permission_background_title,
            body = R.string.permission_background_body,
            confirm = if (refused) R.string.open_settings else R.string.continue_label,
            onConfirm = {
                if (refused) {
                    refused = false
                    appSettings()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    permissions.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                }
            },
            dismiss = R.string.skip,
            onDismiss = { advance(Step.BACKGROUND) },
        )

        Step.NOTIFICATIONS -> TextButtonDialog(
            title = R.string.permission_notifications_title,
            body = R.string.permission_notifications_body,
            confirm = if (refused) R.string.open_settings else R.string.continue_label,
            onConfirm = {
                if (refused) {
                    refused = false
                    appSettings()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            },
            dismiss = R.string.skip,
            onDismiss = { advance(Step.NOTIFICATIONS) },
        )

        Step.BATTERY -> TextButtonDialog(
            title = R.string.battery_title,
            body = R.string.battery_body,
            confirm = R.string.open_settings,
            onConfirm = {
                // The list screen needs no extra permission, unlike the direct request.
                settings.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            },
            dismiss = R.string.skip,
            onDismiss = { advance(Step.BATTERY) },
        )

        Step.GPS_OFF -> TextButtonDialog(
            title = R.string.gps_off_title,
            body = R.string.gps_off_body,
            confirm = R.string.open_settings,
            onConfirm = { settings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            dismiss = R.string.cancel,
            onDismiss = onCancel,
        )
    }
}

@Composable
fun TextButtonDialog(
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    @StringRes dismiss: Int,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        // Tapping outside must not silently skip a step.
        onDismissRequest = {},
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(dismiss)) } },
    )
}
