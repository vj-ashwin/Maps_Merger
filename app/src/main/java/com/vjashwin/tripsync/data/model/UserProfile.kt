package com.vjashwin.tripsync.data.model

data class UserProfile(
    val uid: String,
    val name: String,
    val photoUrl: String?,
    /** One of [MemberColors.palette], as #RRGGBB. */
    val color: String,
)
