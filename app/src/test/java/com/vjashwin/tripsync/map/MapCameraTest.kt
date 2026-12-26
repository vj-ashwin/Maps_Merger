package com.vjashwin.tripsync.map

import androidx.compose.ui.geometry.Offset
import com.vjashwin.tripsync.data.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCameraTest {
    private val chennai = GeoPoint(13.08, 80.27)
    private val ooty = GeoPoint(11.41, 76.69)

    @Test
    fun aSinglePointIsCentredAboveTheSheet() {
        val spot = spotShowing(listOf(ooty), 400f, 800f, MapEdges(bottom = 300f), maxZoom = 15.0)
        assertEquals(15.0, spot.zoom, 0.0)
        assertEquals(ooty.lng, spot.lng, 1e-9)
        // The middle of the view is 150 dp below the point, so further south.
        assertTrue(spot.lat < ooty.lat)
        assertEquals(ooty.lat, spot.shifted(0.0, -150.0).lat, 1e-9)
    }

    @Test
    fun aSheetZoomsFurtherOutToKeepEveryoneVisible() {
        val points = listOf(chennai, ooty)
        val open = spotShowing(points, 400f, 800f, MapEdges(), maxZoom = 15.0)
        val covered = spotShowing(points, 400f, 800f, MapEdges(bottom = 600f), maxZoom = 15.0)
        assertTrue(covered.zoom < open.zoom)
        // Still a valid view when the controls cover everything.
        assertTrue(spotShowing(points, 100f, 100f, MapEdges(bottom = 500f), 15.0).zoom >= 1.0)
    }

    @Test
    fun touchingPinsFormOneGroup() {
        val points = listOf(Offset(0f, 0f), Offset(200f, 0f), Offset(30f, 0f), Offset(60f, 0f))
        assertEquals(listOf(listOf(0, 2, 3), listOf(1)), groupNear(points, distance = 36f))
        assertEquals(emptyList<List<Int>>(), groupNear(emptyList(), distance = 36f))
    }
}
