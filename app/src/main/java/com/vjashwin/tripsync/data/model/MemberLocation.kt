package com.vjashwin.tripsync.data.model

data class MemberLocation(
    val lat: Double,
    val lng: Double,
    val accuracy: Float,
    val speed: Float,
    val bearing: Float,
    /** Percent. */
    val battery: Int,
    val ts: Long,
)
