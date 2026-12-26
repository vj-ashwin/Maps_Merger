package com.vjashwin.tripsync.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vjashwin.tripsync.R
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

// Plain paper background for when the real style cannot be loaded.
private const val FALLBACK_STYLE =
    """{"version":8,"sources":{},"layers":[{"id":"bg","type":"background","paint":{"background-color":"#F3F0E8"}}]}"""

// Sentinel-2 cloudless by EOX: no key, about 10 m per pixel, non-commercial licence.
private const val SATELLITE_STYLE =
    """{"version":8,"sources":{"eox":{"type":"raster","tiles":["https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg"],"tileSize":256,"maxzoom":14}},"layers":[{"id":"eox","type":"raster","source":"eox"}]}"""

/** Lets the screen ask what the map is showing. */
class TripMapState {
    internal var map: MapLibreMap? = null

    fun visibleArea(): MapArea? {
        val bounds = map?.projection?.visibleRegion?.latLngBounds ?: return null
        return MapArea(
            north = bounds.latitudeNorth,
            east = bounds.longitudeEast,
            south = bounds.latitudeSouth,
            west = bounds.longitudeWest,
        )
    }
}

data class MapPin(
    val id: String,
    val lat: Double,
    val lng: Double,
    val name: String,
    /** #RRGGBB. */
    val color: String,
    val detail: String,
    val stale: Boolean,
    /** The destination, drawn as a flag standing on the spot. */
    val flag: Boolean = false,
)

/**
 * The only place that knows the map provider. Pins are drawn by Compose over the map, so they
 * still show when the style or tiles cannot be loaded.
 *
 * The camera fits all pins when the first ones arrive and whenever [fitRequest] changes.
 */
@Composable
fun TripMap(
    pins: List<MapPin>,
    fitRequest: Int,
    satellite: Boolean,
    google: Boolean,
    state: TripMapState,
    onLongPress: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (google) {
        GoogleTripMap(pins, fitRequest, satellite, onLongPress, modifier)
    } else {
        FreeTripMap(pins, fitRequest, satellite, state, onLongPress, modifier)
    }
}

@Composable
private fun FreeTripMap(
    pins: List<MapPin>,
    fitRequest: Int,
    satellite: Boolean,
    state: TripMapState,
    onLongPress: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier,
) {
    val longPress by rememberUpdatedState(onLongPress)
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var cameraMoves by remember { mutableIntStateOf(0) }
    var styleFailed by remember { mutableStateOf(false) }
    var fitted by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    val mapView = remember {
        MapLibre.getInstance(context)
        // TextureView composes correctly with the Compose content drawn over it.
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true))
            .apply { onCreate(null) }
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
        mapView.addOnDidFailLoadingMapListener {
            styleFailed = true
            map?.setStyle(Style.Builder().fromJson(FALLBACK_STYLE))
        }
        mapView.getMapAsync { ready ->
            ready.addOnCameraMoveListener { cameraMoves++ }
            ready.addOnCameraIdleListener { cameraMoves++ }
            ready.addOnMapLongClickListener {
                longPress(it.latitude, it.longitude)
                true
            }
            map = ready
            state.map = ready
        }
        onDispose {
            state.map = null
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(map, attempt, satellite) {
        styleFailed = false
        val style = if (satellite) {
            Style.Builder().fromJson(SATELLITE_STYLE)
        } else {
            Style.Builder().fromUri(STYLE_URL)
        }
        map?.setStyle(style)
    }

    LaunchedEffect(map, fitRequest) {
        fitted = false
    }
    LaunchedEffect(map, fitRequest, pins.isNotEmpty()) {
        val ready = map ?: return@LaunchedEffect
        if (fitted || pins.isEmpty()) return@LaunchedEffect
        // Waits for the view to have a size before moving the camera.
        mapView.post {
            fit(ready, pins, (64 * context.resources.displayMetrics.density).toInt())
            cameraMoves++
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
                                point.x.toInt() - placeable.width / 2,
                                point.y.toInt() - pinAnchor(pin).roundToPx(),
                            )
                        }
                    },
                )
            }
        }

        if (styleFailed) {
            TextButton(
                onClick = {
                    styleFailed = false
                    attempt++
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                Text(stringResource(R.string.map_unavailable))
            }
        }

        // Required by the data and tile providers; do not remove.
        Text(
            text = stringResource(
                if (satellite) R.string.satellite_attribution else R.string.map_attribution,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Black,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .background(Color.White.copy(alpha = 0.8f))
                .padding(horizontal = 4.dp),
        )
    }
}

private fun fit(map: MapLibreMap, pins: List<MapPin>, padding: Int) {
    val points = pins.map { LatLng(it.lat, it.lng) }.distinct()
    val update = if (points.size == 1) {
        CameraUpdateFactory.newLatLngZoom(points.first(), 15.0)
    } else {
        CameraUpdateFactory.newLatLngBounds(
            LatLngBounds.Builder().includes(points).build(),
            padding,
        )
    }
    map.animateCamera(update)
}

/** Distance from the top of a pin to the spot it marks. */
internal fun pinAnchor(pin: MapPin) = if (pin.flag) 29.dp else 10.dp

@Composable
internal fun Pin(pin: MapPin, modifier: Modifier) {
    Column(
        modifier = modifier.alpha(if (pin.stale) 0.55f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pin.flag) {
            // Shifted right so that the pole, not the middle of the icon, is on the spot.
            Image(
                painter = painterResource(R.drawable.ic_flag),
                contentDescription = null,
                modifier = Modifier
                    .offset(x = 9.dp)
                    .size(32.dp),
            )
        } else {
            Box(
                Modifier
                    .size(20.dp)
                    .background(Color(pin.color.toColorInt()), CircleShape)
                    .border(2.dp, Color.White, CircleShape),
            )
        }
        Text(
            text = if (pin.detail.isEmpty()) pin.name else "${pin.name}\n${pin.detail}",
            maxLines = 2,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = Color.Black,
            modifier = Modifier
                .widthIn(max = 160.dp)
                .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
        )
    }
}
