package com.vjashwin.tripsync.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.vjashwin.tripsync.data.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** At zoom 0 MapLibre draws the world this many dp wide. Google starts at half of it. */
private const val WORLD_DP = 512.0

/** What the middle of the map view shows, in MapLibre's zoom levels. */
data class CameraSpot(val lat: Double, val lng: Double, val zoom: Double) {

    /** The spot this many dp to the right and down on screen, with north up. */
    fun shifted(right: Double, down: Double): CameraSpot {
        val world = WORLD_DP * 2.0.pow(zoom)
        return copy(
            lat = latitude(mercatorY(lat) + down / world),
            lng = lng + right / world * 360,
        )
    }
}

/** Parts of the map covered by controls, in dp. */
data class MapEdges(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    /** From the middle of the view to the middle of the uncovered part. */
    val shiftRight: Double get() = (left - right) / 2.0
    val shiftDown: Double get() = (top - bottom) / 2.0
}

private fun mercatorY(lat: Double): Double {
    val radians = lat.coerceIn(-85.0, 85.0) * PI / 180
    return (1 - ln(tan(radians) + 1 / cos(radians)) / PI) / 2
}

private fun latitude(y: Double): Double = atan(sinh(PI * (1 - 2 * y))) * 180 / PI

/** The closest view that keeps all [points] inside the uncovered part of the map. */
internal fun spotShowing(
    points: List<GeoPoint>,
    widthDp: Float,
    heightDp: Float,
    edges: MapEdges,
    maxZoom: Double,
): CameraSpot {
    val ys = points.map { mercatorY(it.lat) }
    val xs = points.map { (it.lng + 180) / 360 }
    val across = xs.max() - xs.min()
    val down = ys.max() - ys.min()
    // Never zero, even when the controls cover almost everything.
    val width = (widthDp - edges.left - edges.right - 2 * PIN_MARGIN_DP).coerceAtLeast(48f)
    val height = (heightDp - edges.top - edges.bottom - 2 * PIN_MARGIN_DP).coerceAtLeast(48f)
    val zoom = min(
        if (across > 0) log2(width / (WORLD_DP * across)) else maxZoom,
        if (down > 0) log2(height / (WORLD_DP * down)) else maxZoom,
    ).coerceIn(1.0, maxZoom)
    val middle = CameraSpot(
        lat = latitude((ys.max() + ys.min()) / 2),
        lng = (xs.max() + xs.min()) / 2 * 360 - 180,
        zoom = zoom,
    )
    return middle.shifted(-edges.shiftRight, -edges.shiftDown)
}

private const val PIN_MARGIN_DP = 32f

/** What the shared map code needs from a provider. */
internal interface MapCamera {
    fun spot(): CameraSpot
    fun zoom(): Double
    fun move(spot: CameraSpot, animate: Boolean)
    fun toScreen(point: GeoPoint): Offset
    fun visibleArea(): MapArea?

    /** Keeps the provider's own logo and compass clear of the controls. */
    fun setEdges(edges: MapEdges)
}

/**
 * The camera, shared by all map types and kept across rotation. [spot] stays null until the map
 * has been fitted once.
 */
class TripMapState internal constructor(internal var spot: CameraSpot?) {
    internal var camera: MapCamera? by mutableStateOf(null)
        private set

    /** Read while placing pins, so they follow the camera. */
    internal var moves by mutableIntStateOf(0)
        private set
    internal var widthDp by mutableStateOf(0f)
    internal var heightDp by mutableStateOf(0f)

    var edges: MapEdges by mutableStateOf(MapEdges())

    var tilesFailed: Boolean by mutableStateOf(false)
        internal set
    internal var tileAttempt by mutableIntStateOf(0)
        private set

    internal val fitted: Boolean get() = spot != null

    internal fun attach(new: MapCamera) {
        new.setEdges(edges)
        spot?.let { new.move(it, animate = false) }
        camera = new
    }

    internal fun detach() {
        camera = null
    }

    internal fun onCameraMoved() {
        moves++
        if (fitted && widthDp > 0) spot = camera?.spot() ?: spot
    }

    /** Moves the camera to show all [points] beside the controls. */
    fun show(points: List<GeoPoint>, maxZoom: Double = 15.0) {
        val current = camera ?: return
        if (points.isEmpty() || widthDp == 0f || heightDp == 0f) return
        val target = spotShowing(points, widthDp, heightDp, edges, maxZoom)
        spot = target
        current.move(target, animate = true)
    }

    /** Moves to one point without zooming out. */
    fun focus(point: GeoPoint) = show(listOf(point), maxZoom = maxOf(camera?.zoom() ?: 0.0, 15.0))

    fun visibleArea(): MapArea? = camera?.visibleArea()

    fun retryTiles() {
        tilesFailed = false
        tileAttempt++
    }

    internal companion object {
        val Saver = listSaver<TripMapState, Double>(
            save = { state -> state.spot?.let { listOf(it.lat, it.lng, it.zoom) }.orEmpty() },
            restore = { saved ->
                TripMapState(
                    saved.takeIf { it.size == 3 }?.let { CameraSpot(it[0], it[1], it[2]) },
                )
            },
        )
    }
}

@Composable
fun rememberTripMapState(): TripMapState =
    rememberSaveable(saver = TripMapState.Saver) { TripMapState(null) }
