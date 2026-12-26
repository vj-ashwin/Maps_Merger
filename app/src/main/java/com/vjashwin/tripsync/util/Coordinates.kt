package com.vjashwin.tripsync.util

private val COORDINATES =
    Regex("""\(?\s*(-?\d{1,3}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)\s*\)?""")

/** Reads "11.41020, 76.69500", as Google Maps copies it. Null for anything else. */
fun parseCoordinates(text: String): Pair<Double, Double>? {
    val match = COORDINATES.matchEntire(text.trim()) ?: return null
    val lat = match.groupValues[1].toDouble()
    val lng = match.groupValues[2].toDouble()
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return lat to lng
}
