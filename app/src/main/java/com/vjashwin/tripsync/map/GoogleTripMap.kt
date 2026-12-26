package com.vjashwin.tripsync.map

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds

/**
 * Google's map with the same Compose pins. Its content may not be saved for offline use, and a
 * rejected key shows as a blank map (see "Authorization failure" in Logcat).
 */
@Composable
internal fun GoogleTripMap(
    pins: List<MapPin>,
    fitRequest: Int,
    satellite: Boolean,
    onLongPress: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val longPress by rememberUpdatedState(onLongPress)
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<GoogleMap?>(null) }
    var cameraMoves by remember { mutableIntStateOf(0) }
    var fitted by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context, GoogleMapOptions()).apply { onCreate(null) }
    }

    DisposableEffect(mapView, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        mapView.getMapAsync { ready ->
            ready.setOnCameraMoveListener { cameraMoves++ }
            ready.setOnCameraIdleListener { cameraMoves++ }
            ready.setOnMapLongClickListener { longPress(it.latitude, it.longitude) }
            map = ready
        }
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(map, satellite) {
        map?.mapType = if (satellite) GoogleMap.MAP_TYPE_HYBRID else GoogleMap.MAP_TYPE_NORMAL
    }

    LaunchedEffect(map, fitRequest) {
        fitted = false
    }
    LaunchedEffect(map, fitRequest, pins.isNotEmpty()) {
        val ready = map ?: return@LaunchedEffect
        if (fitted || pins.isEmpty()) return@LaunchedEffect
        val points = pins.map { LatLng(it.lat, it.lng) }.distinct()
        // Bounds need the view to have a size first.
        mapView.post {
            val update = if (points.size == 1) {
                CameraUpdateFactory.newLatLngZoom(points.first(), 15f)
            } else {
                val bounds = LatLngBounds.Builder().apply { points.forEach { include(it) } }.build()
                val padding = (64 * context.resources.displayMetrics.density).toInt()
                CameraUpdateFactory.newLatLngBounds(bounds, padding)
            }
            ready.animateCamera(update)
        }
        fitted = true
    }

    Box(modifier.clipToBounds()) {
        AndroidView(factory = { mapView })

        map?.let { ready ->
            pins.forEach { pin ->
                Pin(
                    pin,
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        layout(0, 0) {
                            // Reading this state moves the pin when the camera moves.
                            cameraMoves
                            val point = ready.projection.toScreenLocation(LatLng(pin.lat, pin.lng))
                            placeable.place(
                                point.x - placeable.width / 2,
                                point.y - pinAnchor(pin).roundToPx(),
                            )
                        }
                    },
                )
            }
        }
    }
}
