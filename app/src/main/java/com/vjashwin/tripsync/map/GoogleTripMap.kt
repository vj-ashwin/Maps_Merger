package com.vjashwin.tripsync.map

import android.graphics.Point
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.vjashwin.tripsync.data.model.GeoPoint

/**
 * Google's map. Its content may not be saved for offline use, and a rejected key shows as a
 * blank map (see "Authorization failure" in Logcat).
 */
@Composable
internal fun GoogleMapView(
    satellite: Boolean,
    state: TripMapState,
    onTap: () -> Unit,
    onLongPress: (GeoPoint) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val context = LocalContext.current
    var map by remember { mutableStateOf<GoogleMap?>(null) }

    val mapView = remember {
        MapView(context, GoogleMapOptions()).apply { onCreate(null) }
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
        // The free map's warning does not apply here.
        state.tilesFailed = false
        mapView.getMapAsync { ready ->
            if (!active) return@getMapAsync
            state.attach(GoogleCamera(ready, mapView))
            ready.setOnCameraMoveListener(state::onCameraMoved)
            ready.setOnCameraIdleListener(state::onCameraMoved)
            ready.setOnMapClickListener { tap() }
            ready.setOnMapLongClickListener { longPress(GeoPoint(it.latitude, it.longitude)) }
            map = ready
        }
        onDispose { active = false }
    }

    LaunchedEffect(map, satellite) {
        map?.mapType = if (satellite) GoogleMap.MAP_TYPE_HYBRID else GoogleMap.MAP_TYPE_NORMAL
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}

/** Google's zoom levels are one higher than MapLibre's for the same view. */
private const val ZOOM_OFFSET = 1

private class GoogleCamera(private val map: GoogleMap, private val view: View) : MapCamera {
    private var edges = MapEdges()

    // Asked from the projection: with padding, Google's own target is not the middle of the view.
    override fun spot(): CameraSpot {
        val middle = map.projection.fromScreenLocation(Point(view.width / 2, view.height / 2))
        return CameraSpot(middle.latitude, middle.longitude, zoom())
    }

    override fun zoom(): Double = map.cameraPosition.zoom.toDouble() - ZOOM_OFFSET

    override fun move(spot: CameraSpot, animate: Boolean) {
        val target = spot.shifted(edges.shiftRight, edges.shiftDown)
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition(
                LatLng(target.lat, target.lng),
                spot.zoom.toFloat() + ZOOM_OFFSET,
                0f,
                0f,
            ),
        )
        if (animate) map.animateCamera(update) else map.moveCamera(update)
    }

    override fun toScreen(point: GeoPoint): Offset {
        val screen = map.projection.toScreenLocation(LatLng(point.lat, point.lng))
        return Offset(screen.x.toFloat(), screen.y.toFloat())
    }

    override fun visibleArea(): MapArea {
        val bounds = map.projection.visibleRegion.latLngBounds
        return MapArea(
            north = bounds.northeast.latitude,
            east = bounds.northeast.longitude,
            south = bounds.southwest.latitude,
            west = bounds.southwest.longitude,
        )
    }

    override fun setEdges(edges: MapEdges) {
        this.edges = edges
        val density = view.resources.displayMetrics.density
        fun px(dp: Float) = (dp * density).toInt()
        map.setPadding(px(edges.left), px(edges.top), px(edges.right), px(edges.bottom))
    }
}
