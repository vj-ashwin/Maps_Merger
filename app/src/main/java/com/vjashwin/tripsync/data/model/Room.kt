package com.vjashwin.tripsync.data.model

data class Room(
    val code: String,
    val name: String,
    val ownerUid: String,
    val members: List<RoomMember>,
    val destination: Destination? = null,
)

data class RoomMember(
    val uid: String,
    val name: String,
    /** One of [MemberColors.palette], as #RRGGBB. */
    val color: String,
    val joinedAt: Long,
    val sharing: Boolean,
)
