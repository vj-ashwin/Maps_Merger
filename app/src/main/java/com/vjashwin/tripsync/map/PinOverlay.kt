package com.vjashwin.tripsync.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.ui.components.Initial
import com.vjashwin.tripsync.ui.components.readableOn
import com.vjashwin.tripsync.ui.theme.TripTeal
import kotlin.math.roundToInt

enum class PinKind { MEMBER, ME, DESTINATION, CANDIDATE }

data class MapPin(
    val id: String,
    val point: GeoPoint,
    val name: String,
    /** #RRGGBB. Not used by the flags. */
    val color: String = "#000000",
    val kind: PinKind = PinKind.MEMBER,
    val stale: Boolean = false,
) {
    val isPerson get() = kind == PinKind.MEMBER || kind == PinKind.ME
}

private val CIRCLE = 36.dp

/** Android's smallest comfortable touch size. */
private val TOUCH = 48.dp

/** From here on, people are far enough apart for their names to fit. */
private const val LABEL_ZOOM = 14.5

/**
 * Splits [points] into groups that touch: each is within [distance] of another in its group.
 * Returns indexes into [points].
 */
internal fun groupNear(points: List<Offset>, distance: Float): List<List<Int>> {
    val left = points.indices.toMutableList()
    val groups = mutableListOf<List<Int>>()
    while (left.isNotEmpty()) {
        val group = mutableListOf(left.removeAt(0))
        var next = 0
        while (next < group.size) {
            val from = points[group[next++]]
            val near = left.filter { (points[it] - from).getDistance() < distance }
            left.removeAll(near)
            group += near
        }
        groups += group.sorted()
    }
    return groups
}

/** Draws the pins for every map type, over the map, so they show even when tiles do not load. */
@Composable
internal fun PinOverlay(
    pins: List<MapPin>,
    selectedId: String?,
    state: TripMapState,
    onPinClick: (String) -> Unit,
) {
    val camera = state.camera ?: return
    val touching = with(LocalDensity.current) { CIRCLE.toPx() }
    val people = pins.filter { it.isPerson && it.id != selectedId }
    // Recomposes only when the groups change, not on every camera frame.
    val groups by remember(people, camera, touching) {
        derivedStateOf {
            state.moves
            groupNear(people.map { camera.toScreen(it.point) }, touching)
                .map { group -> group.map(people::get) }
        }
    }
    val labels by remember(camera) {
        derivedStateOf {
            state.moves
            camera.zoom() >= LABEL_ZOOM
        }
    }

    pins.filterNot { it.isPerson }.forEach { pin ->
        key(pin.id) { FlagPin(pin, Modifier.onMap(state, camera, listOf(pin.point), FLAG_ANCHOR)) }
    }
    groups.forEach { group ->
        key(group.joinToString { it.id }) {
            val place = Modifier.onMap(state, camera, group.map { it.point }, TOUCH / 2)
            if (group.size == 1) {
                PersonPin(group[0], labels, place, onClick = { onPinClick(group[0].id) })
            } else {
                GroupPin(
                    group,
                    labels,
                    place,
                    onClick = { state.show(group.map { it.point }, maxZoom = GROUP_ZOOM) },
                )
            }
        }
    }
    // Last, so that it is on top.
    pins.firstOrNull { it.isPerson && it.id == selectedId }?.let { pin ->
        PersonPin(
            pin,
            label = true,
            modifier = Modifier.onMap(state, camera, listOf(pin.point), TOUCH / 2),
            onClick = { onPinClick(pin.id) },
        )
    }
}

private const val GROUP_ZOOM = 18.0

/** Where the foot of the flag's pole is, from the top of the pin. */
private val FLAG_ANCHOR = 29.dp

/** Centres a pin on the average of [points], with [anchor] from its top on the spot. */
private fun Modifier.onMap(
    state: TripMapState,
    camera: MapCamera,
    points: List<GeoPoint>,
    anchor: Dp,
) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(0, 0) {
        // Reading this moves the pin when the camera moves.
        state.moves
        val spots = points.map(camera::toScreen)
        placeable.place(
            spots.map { it.x }.average().roundToInt() - placeable.width / 2,
            spots.map { it.y }.average().roundToInt() - anchor.roundToPx(),
        )
    }
}

@Composable
private fun PersonPin(pin: MapPin, label: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fill = Color(pin.color.toColorInt())
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(TOUCH)
                .semantics { contentDescription = pin.name }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .alpha(if (pin.stale) 0.6f else 1f)
                    // A second ring marks the user's own pin.
                    .then(
                        if (pin.kind == PinKind.ME) {
                            Modifier.border(3.dp, TripTeal, CircleShape).padding(3.dp)
                        } else {
                            Modifier
                        },
                    )
                    .size(CIRCLE)
                    .background(fill, CircleShape)
                    .border(2.5.dp, if (pin.stale) STALE_RING else Color.White, CircleShape)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Initial(pin.name, readableOn(fill), CIRCLE)
            }
            if (pin.stale) {
                Icon(
                    painter = painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .background(Color.White, CircleShape),
                )
            }
        }
        if (label) PinLabel(pin.name)
    }
}

private val STALE_RING = Color(0xFF9E9E9E)

@Composable
private fun GroupPin(pins: List<MapPin>, label: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val names = pins.joinToString { it.name }
    val description = stringResource(R.string.map_group, pins.size, names)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(TOUCH)
                .semantics { contentDescription = description }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(TripTeal, CircleShape)
                    .border(2.5.dp, Color.White, CircleShape)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Initial(pins.size.toString(), Color.White, CIRCLE)
            }
        }
        // People side by side never separate, however far the map is zoomed in.
        if (label) PinLabel(names)
    }
}

@Composable
private fun FlagPin(pin: MapPin, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Shifted right so that the pole, not the middle of the icon, is on the spot.
        Image(
            painter = painterResource(R.drawable.ic_flag),
            contentDescription = null,
            colorFilter = if (pin.kind == PinKind.CANDIDATE) ColorFilter.tint(TripTeal) else null,
            modifier = Modifier
                .offset(x = 9.dp)
                .size(32.dp),
        )
        if (pin.name.isNotBlank()) PinLabel(pin.name)
    }
}

@Composable
private fun PinLabel(text: String) {
    Text(
        text = text,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        color = Color.Black,
        modifier = Modifier
            .widthIn(max = 160.dp)
            .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp),
    )
}
