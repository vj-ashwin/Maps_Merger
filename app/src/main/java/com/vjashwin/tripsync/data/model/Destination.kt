package com.vjashwin.tripsync.data.model

data class Destination(
    val lat: Double,
    val lng: Double,
    val name: String,
    val setBy: String,
    val setAt: Long,
)

/** A search result. */
data class Place(val name: String, val lat: Double, val lng: Double)
