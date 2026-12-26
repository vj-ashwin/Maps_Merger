package com.vjashwin.tripsync.map

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val percent: Int, val waiting: Boolean) : DownloadState
    data class Done(val megabytes: Int) : DownloadState
    data object TooLarge : DownloadState
    data object Failed : DownloadState
    data object Deleted : DownloadState
}

/**
 * Saves the normal map for use without signal. Downloads keep to OpenFreeMap's limits: 3,000
 * tiles and 50 MB each, started by the user, with MapLibre's default request settings. MapLibre's
 * User-Agent already names this app.
 */
object OfflineAreas {
    private const val TAG = "OfflineAreas"
    private const val MAX_ZOOM = 14

    // Below 3,000 to leave room for the style's other tile source.
    private const val MAX_TILES = 2_500L
    private const val MAX_BYTES = 50_000_000L

    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    private var region: OfflineRegion? = null

    // Lets callbacks from a cancelled download be ignored.
    private var generation = 0

    fun download(context: Context, area: MapArea) {
        if (_state.value is DownloadState.Running) return
        if (area.tileCount(MAX_ZOOM) > MAX_TILES) {
            _state.value = DownloadState.TooLarge
            return
        }
        _state.value = DownloadState.Running(0, waiting = false)
        val mine = ++generation
        val app = context.applicationContext
        MapLibre.getInstance(app)
        val definition = OfflineTilePyramidRegionDefinition(
            STYLE_URL,
            LatLngBounds.from(area.north, area.east, area.south, area.west),
            0.0,
            MAX_ZOOM.toDouble(),
            app.resources.displayMetrics.density,
            false,
        )
        OfflineManager.getInstance(app).createOfflineRegion(
            definition,
            ByteArray(0),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    if (mine != generation) {
                        delete(offlineRegion)
                        return
                    }
                    region = offlineRegion
                    offlineRegion.setObserver(observer(offlineRegion, mine))
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    Log.w(TAG, "Could not start the download")
                    if (mine == generation) _state.value = DownloadState.Failed
                }
            },
        )
    }

    fun cancel() {
        generation++
        region?.let { delete(it) }
        region = null
        _state.value = DownloadState.Idle
    }

    fun dismiss() {
        if (_state.value !is DownloadState.Running) _state.value = DownloadState.Idle
    }

    fun deleteAll(context: Context) {
        cancel()
        val app = context.applicationContext
        MapLibre.getInstance(app)
        OfflineManager.getInstance(app).listOfflineRegions(
            object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    offlineRegions?.forEach { delete(it) }
                    _state.value = DownloadState.Deleted
                }

                override fun onError(error: String) {
                    _state.value = DownloadState.Failed
                }
            },
        )
    }

    private fun observer(offlineRegion: OfflineRegion, mine: Int) =
        object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (mine != generation) return
                when {
                    status.completedResourceSize > MAX_BYTES -> stop(DownloadState.TooLarge)
                    status.isComplete -> {
                        offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                        region = null
                        generation++
                        _state.value = DownloadState.Done(
                            (status.completedResourceSize / 1_000_000).toInt().coerceAtLeast(1),
                        )
                    }
                    else -> {
                        val required = status.requiredResourceCount.coerceAtLeast(1)
                        val percent = (status.completedResourceCount * 100 / required).toInt()
                        _state.value = DownloadState.Running(percent.coerceIn(0, 99), false)
                    }
                }
            }

            // Usually lost signal. MapLibre carries on by itself when it returns.
            override fun onError(error: OfflineRegionError) {
                val running = _state.value as? DownloadState.Running ?: return
                if (mine == generation) _state.value = running.copy(waiting = true)
            }

            override fun mapboxTileCountLimitExceeded(limit: Long) {
                if (mine == generation) stop(DownloadState.TooLarge)
            }
        }

    private fun stop(result: DownloadState) {
        cancel()
        _state.value = result
    }

    private fun delete(offlineRegion: OfflineRegion) {
        offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
        offlineRegion.delete(
            object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() = Unit

                override fun onError(error: String) {
                    Log.w(TAG, "Could not delete a saved area")
                }
            },
        )
    }
}
