package com.vjashwin.tripsync.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.vjashwin.tripsync.R

/** Starts directions in the Google Maps app, or just shows the place in any map app. */
fun navigateTo(context: Context, lat: Double, lng: Double, label: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lng"))
                .setPackage("com.google.android.apps.maps"),
        )
    } catch (e: ActivityNotFoundException) {
        openInMaps(context, lat, lng, label)
    }
}

/** Opens the Google Maps app, or any map app, for the user to look a place up. */
fun findInMaps(context: Context) = view(context, Uri.parse("geo:0,0?q="))

/** Shows a position in the Google Maps app, or any map app. No API key is involved. */
fun openInMaps(context: Context, lat: Double, lng: Double, label: String) {
    view(context, Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})"))
}

private fun view(context: Context, uri: Uri) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"),
        )
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (noMapApp: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_map_app, Toast.LENGTH_LONG).show()
        }
    }
}
