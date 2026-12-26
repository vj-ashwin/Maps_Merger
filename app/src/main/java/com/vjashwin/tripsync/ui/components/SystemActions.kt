package com.vjashwin.tripsync.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log

private const val TAG = "SystemActions"

fun appSettingsIntent(context: Context) = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package", context.packageName, null),
)

/** Opens a settings screen, or this app's own settings on phones that lack that screen. */
fun openSettings(
    context: Context,
    action: String,
    start: (Intent) -> Unit = context::startActivity,
) {
    for (intent in listOf(Intent(action), appSettingsIntent(context))) {
        try {
            start(intent)
            return
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No settings screen for ${intent.action}")
        } catch (e: SecurityException) {
            Log.w(TAG, "Settings screen refused: ${intent.action}")
        }
    }
}

/** Call only when the user asks to paste: Android shows a notice each time. */
fun clipboardText(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java)
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()

fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(label, text))
}
