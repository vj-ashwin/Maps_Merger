package com.vjashwin.tripsync.map

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

data class MapArea(val north: Double, val east: Double, val south: Double, val west: Double) {

    /** Map tiles needed to cover this area from zoom 0 up to [maxZoom]. */
    fun tileCount(maxZoom: Int): Long = (0..maxZoom).sumOf { zoom ->
        val columns = column(east, zoom) - column(west, zoom) + 1
        val rows = row(south, zoom) - row(north, zoom) + 1
        columns.coerceAtLeast(1) * rows.coerceAtLeast(1)
    }

    private fun column(lng: Double, zoom: Int): Long {
        val size = 1L shl zoom
        return floor((lng + 180) / 360 * size).toLong().coerceIn(0, size - 1)
    }

    private fun row(lat: Double, zoom: Int): Long {
        val size = 1L shl zoom
        val radians = lat.coerceIn(-85.0, 85.0) * PI / 180
        val y = (1 - ln(tan(radians) + 1 / cos(radians)) / PI) / 2
        return floor(y * size).toLong().coerceIn(0, size - 1)
    }
}
