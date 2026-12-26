package com.vjashwin.tripsync.ui

import androidx.annotation.StringRes
import com.vjashwin.tripsync.data.model.Destination
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.data.model.MemberLocation
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.data.model.Room
import com.vjashwin.tripsync.map.MapType
import com.vjashwin.tripsync.util.TrackingThresholds
import com.vjashwin.tripsync.util.distanceMetres

/** Same limit as the database rules. */
const val MAX_PLACE_NAME = 120

/** A member with everything the map screen shows about them. */
data class MapMember(
    val uid: String,
    val name: String,
    val color: String,
    val isMe: Boolean,
    val sharing: Boolean,
    /** Null until a first position arrives. The fields below belong to it. */
    val point: GeoPoint? = null,
    val minutesAgo: Int = 0,
    val stale: Boolean = false,
    val battery: Int? = null,
    val metresToGo: Double? = null,
    val metresFromMe: Double? = null,
) {
    val arrived: Boolean
        get() = metresToGo != null && metresToGo <= TrackingThresholds.ARRIVED_METRES
}

data class MapTrip(
    val name: String,
    val isOwner: Boolean,
    val destination: Destination?,
    /** This phone, shared or not. */
    val me: GeoPoint?,
    /** From this phone, in a straight line. */
    val metresToGo: Double?,
    /** Closest to the destination first; unknown positions last. */
    val members: List<MapMember>,
) {
    /** Age of the newest position of anyone else. */
    val newestMinutes: Int?
        get() = members.filter { !it.isMe && it.point != null }.minOfOrNull { it.minutesAgo }
}

sealed interface MapContent {
    data object Loading : MapContent
    data object Unavailable : MapContent
    data object Ended : MapContent
    data class Ready(val trip: MapTrip) : MapContent
}

enum class Sharing { OFF, STARTING, ON, FAILED }

data class SearchState(
    val running: Boolean = false,
    val results: List<Place> = emptyList(),
    @StringRes val message: Int? = null,
)

data class MapUiState(
    val content: MapContent = MapContent.Loading,
    val online: Boolean = true,
    val type: MapType = MapType.STANDARD,
    val sharing: Sharing = Sharing.OFF,
    /** Name of another trip that is receiving the location. */
    val sharingElsewhere: String? = null,
    val selectedUid: String? = null,
    /** A spot the owner is about to make the destination. */
    val candidate: Place? = null,
    val saving: Boolean = false,
    val search: SearchState = SearchState(),
    @StringRes val notice: Int? = null,
)

/** [ownFix] stands in for this phone's position while it is not being shared. */
internal fun mapTrip(
    room: Room,
    locations: Map<String, MemberLocation>,
    uid: String,
    ownFix: GeoPoint?,
    now: Long,
): MapTrip {
    val goal = room.destination?.let { GeoPoint(it.lat, it.lng) }
    val me = locations[uid]?.let { GeoPoint(it.lat, it.lng) } ?: ownFix
    val members = room.members.map { member ->
        val location = locations[member.uid]
        val point = location?.let { GeoPoint(it.lat, it.lng) }
        val age = (now - (location?.ts ?: now)).coerceAtLeast(0)
        MapMember(
            uid = member.uid,
            name = member.name,
            color = member.color,
            isMe = member.uid == uid,
            sharing = member.sharing,
            point = point,
            minutesAgo = (age / 60_000).toInt(),
            stale = age > TrackingThresholds.STALE_MS,
            // Phones that cannot tell report something outside this range.
            battery = location?.battery?.takeIf { it in 1..100 },
            metresToGo = distance(point, goal),
            metresFromMe = if (member.uid == uid) null else distance(point, me),
        )
    }
    return MapTrip(
        name = room.name.ifBlank { room.code },
        isOwner = room.ownerUid == uid,
        destination = room.destination,
        me = me,
        metresToGo = distance(me, goal),
        members = members.sortedBy { it.metresToGo ?: Double.MAX_VALUE },
    )
}

private fun distance(from: GeoPoint?, to: GeoPoint?): Double? =
    if (from == null || to == null) null else distanceMetres(from.lat, from.lng, to.lat, to.lng)
