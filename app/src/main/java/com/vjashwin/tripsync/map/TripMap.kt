package com.vjashwin.tripsync.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.GeoPoint
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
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

/** The trip and its destination often arrive just before the friends' positions. */
private const val FIRST_FIT_DELAY_MS = 400L

/**
 * The only place that knows the map providers. On the first open the camera fits all pins; after
 * that it stays where the user left it, also when [type] changes. Without pins it starts at [me].
 *
 * The caller must keep [MapAttribution] visible.
 */
@Composable
fun TripMap(
    pins: List<MapPin>,
    me: GeoPoint?,
    selectedId: String?,
    type: MapType,
    state: TripMapState,
    onPinClick: (String) -> Unit,
    onTap: () -> Unit,
    onLongPress: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    LaunchedEffect(state.camera, state.widthDp > 0, pins.size, me != null) {
        val points = pins.map { it.point }.ifEmpty { listOfNotNull(me) }
        if (state.fitted || points.isEmpty()) return@LaunchedEffect
        delay(FIRST_FIT_DELAY_MS)
        state.show(points)
    }
    LaunchedEffect(state.camera, state.edges) { state.camera?.setEdges(state.edges) }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged {
                with(density) {
                    state.widthDp = it.width.toDp().value
                    state.heightDp = it.height.toDp().value
                }
            },
    ) {
        if (type.google) {
            GoogleMapView(type.satellite, state, onTap, onLongPress)
        } else {
            FreeMapView(type.satellite, state, onTap, onLongPress)
        }
        PinOverlay(pins, selectedId, state, onPinClick)
    }
}

/** Required by the data and tile providers; do not remove. Google draws its own logo. */
@Composable
fun MapAttribution(type: MapType, modifier: Modifier = Modifier) {
    if (type.google) return
    Text(
        text = stringResource(
            if (type.satellite) R.string.satellite_attribution else R.string.map_attribution,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = Color.Black,
        modifier = modifier
            .background(Color.White.copy(alpha = 0.8f))
            .padding(horizontal = 4.dp),
    )
}

@Composable
private fun FreeMapView(
    satellite: Boolean,
    state: TripMapState,
    onTap: () -> Unit,
    onLongPress: (GeoPoint) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val context = LocalContext.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }

    val mapView = remember {
        MapLibre.getInstance(context)
        // TextureView composes correctly with the Compose content drawn over it. The logo and
        // info button would be under the controls; MapAttribution has the required text.
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .logoEnabled(false)
            .attributionEnabled(false)
        MapView(context, options).apply { onCreate(null) }
    }

    MapLifecycle(
        key = mapView,
        onStart = mapView::onStart,
        onResume = mapView::onResume,
        onPause = mapView::onPause,
        onStop = mapView::onStop,
        onDestroy = {
            state.detach()
            mapView.onDestroy()
        },
    )
    DisposableEffect(mapView) {
        var active = true
        mapView.addOnDidFailLoadingMapListener {
            state.tilesFailed = true
            map?.setStyle(Style.Builder().fromJson(FALLBACK_STYLE))
        }
        mapView.getMapAsync { ready ->
            if (!active) return@getMapAsync
            state.attach(FreeCamera(ready, context.resources.displayMetrics.density))
            ready.addOnCameraMoveListener(state::onCameraMoved)
            ready.addOnCameraIdleListener(state::onCameraMoved)
            ready.addOnMapClickListener {
                tap()
                false
            }
            ready.addOnMapLongClickListener {
                longPress(GeoPoint(it.latitude, it.longitude))
                true
            }
            map = ready
        }
        onDispose { active = false }
    }

    LaunchedEffect(map, state.tileAttempt, satellite) {
        state.tilesFailed = false
        val style = if (satellite) {
            Style.Builder().fromJson(SATELLITE_STYLE)
        } else {
            Style.Builder().fromUri(STYLE_URL)
        }
        map?.setStyle(style)
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}

private class FreeCamera(private val map: MapLibreMap, private val density: Float) : MapCamera {

    override fun spot(): CameraSpot {
        val position = map.cameraPosition
        val target = position.target ?: LatLng()
        return CameraSpot(target.latitude, target.longitude, position.zoom)
    }

    override fun zoom(): Double = map.cameraPosition.zoom

    override fun move(spot: CameraSpot, animate: Boolean) {
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(LatLng(spot.lat, spot.lng))
                .zoom(spot.zoom)
                .bearing(0.0)
                .tilt(0.0)
                .build(),
        )
        if (animate) map.animateCamera(update) else map.moveCamera(update)
    }

    override fun toScreen(point: GeoPoint): Offset {
        val screen = map.projection.toScreenLocation(LatLng(point.lat, point.lng))
        return Offset(screen.x, screen.y)
    }

    override fun visibleArea(): MapArea {
        val bounds = map.projection.visibleRegion.latLngBounds
        return MapArea(
            north = bounds.latitudeNorth,
            east = bounds.longitudeEast,
            south = bounds.latitudeSouth,
            west = bounds.longitudeWest,
        )
    }

    override fun setEdges(edges: MapEdges) {
        fun px(dp: Float) = (dp * density).toInt()
        map.uiSettings.setCompassMargins(0, px(edges.top + 8), px(edges.right + 12), 0)
    }
}

/** Passes the screen's lifecycle on to a map view, and ends it when the map is removed. */
@Composable
internal fun MapLifecycle(
    key: Any,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onDestroy: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(key, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> onStart()
                Lifecycle.Event.ON_RESUME -> onResume()
                Lifecycle.Event.ON_PAUSE -> onPause()
                Lifecycle.Event.ON_STOP -> onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onStop()
            onDestroy()
        }
    }
}
