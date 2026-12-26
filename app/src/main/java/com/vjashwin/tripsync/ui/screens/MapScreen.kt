@file:OptIn(ExperimentalMaterial3Api::class)

package com.vjashwin.tripsync.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.GeoPoint
import com.vjashwin.tripsync.data.model.Place
import com.vjashwin.tripsync.map.MapAttribution
import com.vjashwin.tripsync.map.MapEdges
import com.vjashwin.tripsync.map.MapPin
import com.vjashwin.tripsync.map.MapType
import com.vjashwin.tripsync.map.PinKind
import com.vjashwin.tripsync.map.TripMap
import com.vjashwin.tripsync.map.TripMapState
import com.vjashwin.tripsync.map.rememberTripMapState
import com.vjashwin.tripsync.ui.MapContent
import com.vjashwin.tripsync.ui.MapTrip
import com.vjashwin.tripsync.ui.MapUiState
import com.vjashwin.tripsync.ui.components.AppScreen
import com.vjashwin.tripsync.ui.components.LoadingContent
import com.vjashwin.tripsync.ui.components.MessageContent
import com.vjashwin.tripsync.ui.components.NoticeEffect
import com.vjashwin.tripsync.ui.components.SharingPermissionFlow
import com.vjashwin.tripsync.ui.components.SmsLocationDialog
import com.vjashwin.tripsync.ui.components.WarningBanner
import com.vjashwin.tripsync.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What the map screen can ask for. */
data class MapActions(
    val onBack: () -> Unit = {},
    val onShowTrips: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onType: (MapType) -> Unit = {},
    val onSelect: (String?) -> Unit = {},
    val onPropose: (Place) -> Unit = {},
    val onDropCandidate: () -> Unit = {},
    val onSaveCandidate: (String) -> Unit = {},
    val onClearDestination: () -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onClearSearch: () -> Unit = {},
    val onStartSharing: () -> Unit = {},
    val onStopSharing: () -> Unit = {},
    val onNoticeShown: () -> Unit = {},
)

@Composable
fun MapScreen(state: MapUiState, actions: MapActions) {
    when (val content = state.content) {
        is MapContent.Ready -> LiveMap(content.trip, state, actions)

        MapContent.Loading -> AppScreen("", actions.onBack) {
            LoadingContent(R.string.map_loading, Modifier.padding(it))
        }

        MapContent.Unavailable -> AppScreen("", actions.onBack) {
            MessageContent(
                text = R.string.room_load_failed,
                action = R.string.retry,
                onAction = actions.onRetry,
                modifier = Modifier.padding(it),
            )
        }

        MapContent.Ended -> AppScreen("", actions.onBack) {
            MessageContent(
                text = R.string.room_ended,
                action = R.string.trips_show,
                onAction = actions.onShowTrips,
                modifier = Modifier.padding(it),
            )
        }
    }
}

private val PANEL_WIDTH = 360.dp
private val HANDLE_HEIGHT = 24.dp
private val TOP_CONTROLS = 64.dp

/** At least this much of the map stays visible above an open sheet. */
private const val MAX_SHEET_SHARE = 0.65f

@Composable
private fun LiveMap(trip: MapTrip, state: MapUiState, actions: MapActions) {
    val mapState = rememberTripMapState()
    val snackbar = remember { SnackbarHostState() }
    var asking by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var sendingSms by rememberSaveable { mutableStateOf(false) }
    var savingArea by rememberSaveable { mutableStateOf(false) }

    val sheet: @Composable (onHeaderHeight: (Int) -> Unit) -> Unit = { onHeaderHeight ->
        MapSheet(
            trip = trip,
            state = state,
            actions = actions,
            onShare = { on -> if (on) asking = true else actions.onStopSharing() },
            onSetDestination = {
                actions.onClearSearch()
                searching = true
            },
            onOfflineMap = { savingArea = true },
            onSms = { sendingSms = true },
            onHeaderHeight = onHeaderHeight,
        )
    }

    NoticeEffect(state.notice, snackbar, actions.onNoticeShown)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        if (maxWidth >= 600.dp) {
            SidePanelLayout(trip, state, actions, mapState, snackbar, sheet)
        } else {
            BottomSheetLayout(trip, state, actions, mapState, snackbar, maxHeight, sheet)
        }
    }
    BackHandler(enabled = state.candidate != null || state.selectedUid != null) {
        if (state.candidate != null) actions.onDropCandidate() else actions.onSelect(null)
    }

    if (asking) {
        SharingPermissionFlow(
            onReady = {
                asking = false
                actions.onStartSharing()
            },
            onCancel = { asking = false },
        )
    }
    if (searching) {
        DestinationSheet(
            hasDestination = trip.destination != null,
            search = state.search,
            onSearch = actions.onSearch,
            onPick = {
                searching = false
                actions.onPropose(it)
            },
            onRemove = {
                searching = false
                actions.onClearDestination()
            },
            onClose = { searching = false },
        )
    }
    if (sendingSms) SmsLocationDialog(onClose = { sendingSms = false })
    if (savingArea) OfflineMapDialog(mapState, onClose = { savingArea = false })
}

/** Landscape and wide windows: the controls go beside the map. */
@Composable
private fun SidePanelLayout(
    trip: MapTrip,
    state: MapUiState,
    actions: MapActions,
    mapState: TripMapState,
    snackbar: SnackbarHostState,
    sheet: @Composable (onHeaderHeight: (Int) -> Unit) -> Unit,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val left = insets.calculateLeftPadding(LocalLayoutDirection.current)
    val edges = MapEdges(
        left = left.value,
        top = (insets.calculateTopPadding() + TOP_CONTROLS).value,
        bottom = insets.calculateBottomPadding().value,
    )
    FollowSelection(trip, state, mapState, edges) {}

    Row(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            MapWithControls(
                trip,
                state,
                actions,
                mapState,
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Top),
                ),
            ) {
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Start + WindowInsetsSides.Bottom,
                            ),
                        ),
                ) {
                    BottomControls(trip, state, mapState)
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .width(PANEL_WIDTH)
                .fillMaxHeight(),
        ) {
            Box(
                Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.End + WindowInsetsSides.Vertical,
                        ),
                    )
                    .padding(top = Spacing.m),
            ) {
                sheet {}
            }
        }
    }
}

@Composable
private fun BottomSheetLayout(
    trip: MapTrip,
    state: MapUiState,
    actions: MapActions,
    mapState: TripMapState,
    snackbar: SnackbarHostState,
    height: Dp,
    sheet: @Composable (onHeaderHeight: (Int) -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scaffold = rememberBottomSheetScaffoldState(snackbarHostState = snackbar)
    val sheetState = scaffold.bottomSheetState
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheet = height * MAX_SHEET_SHARE
    var headerPx by remember { mutableIntStateOf(0) }
    var sheetPx by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }

    // Fits the header at any font size, but never hides the map.
    val header = with(density) { headerPx.toDp() }
    val peek = (HANDLE_HEIGHT + header + navigationBar).coerceAtMost(maxSheet)
    val covered = if (sheetState.targetValue == SheetValue.Expanded) {
        with(density) { sheetPx.toDp() } + HANDLE_HEIGHT
    } else {
        peek
    }
    val edges = MapEdges(
        top = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TOP_CONTROLS).value,
        bottom = covered.value,
    )
    val collapse: () -> Unit = { scope.launch { sheetState.partialExpand() } }
    FollowSelection(trip, state, mapState, edges) { sheetState.partialExpand() }
    BackHandler(enabled = sheetState.currentValue == SheetValue.Expanded, onBack = collapse)

    BottomSheetScaffold(
        scaffoldState = scaffold,
        sheetPeekHeight = peek,
        sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        sheetDragHandle = { SheetHandle() },
        sheetContent = {
            Box(
                Modifier
                    .heightIn(max = maxSheet - HANDLE_HEIGHT)
                    .onSizeChanged { sheetPx = it.height },
            ) {
                sheet { headerPx = it }
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { heightPx = it.height },
        ) {
            MapWithControls(
                trip,
                state,
                actions,
                mapState,
                Modifier.windowInsetsPadding(WindowInsets.statusBars),
            ) {
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        // Read while placing, so the attribution stays above the moving sheet.
                        .offset {
                            val top = sheetState.topOr(heightPx - peek.toPx())
                            IntOffset(0, -(heightPx - top).roundToInt().coerceAtLeast(0))
                        },
                ) {
                    BottomControls(trip, state, mapState)
                }
            }
        }
    }
}

/** The sheet has no position until it is first laid out. */
private fun SheetState.topOr(default: Float): Float = try {
    requireOffset()
} catch (e: IllegalStateException) {
    default
}

@Composable
private fun SheetHandle() {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HANDLE_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

/** Brings a tapped member, or a spot being chosen, into view. */
@Composable
private fun FollowSelection(
    trip: MapTrip,
    state: MapUiState,
    mapState: TripMapState,
    edges: MapEdges,
    /** Returns once the controls are out of the way, so the free part of the map is known. */
    onFocus: suspend () -> Unit,
) {
    LaunchedEffect(edges) { mapState.edges = edges }
    LaunchedEffect(state.selectedUid) {
        val point = trip.members.firstOrNull { it.uid == state.selectedUid }?.point
        if (point != null) {
            onFocus()
            mapState.focus(point)
        }
    }
    LaunchedEffect(state.candidate) {
        state.candidate?.let {
            onFocus()
            mapState.focus(GeoPoint(it.lat, it.lng))
        }
    }
}

@Composable
private fun MapWithControls(
    trip: MapTrip,
    state: MapUiState,
    actions: MapActions,
    mapState: TripMapState,
    topInsets: Modifier,
    bottom: @Composable BoxScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        val dropped = stringResource(R.string.destination_default_name)
        TripMap(
            pins = pins(trip, state.candidate),
            me = trip.me,
            selectedId = state.selectedUid,
            type = state.type,
            state = mapState,
            onPinClick = actions.onSelect,
            onTap = { actions.onSelect(null) },
            onLongPress = { actions.onPropose(Place(dropped, it.lat, it.lng)) },
            modifier = Modifier.fillMaxSize(),
        )
        // The status bar's icons follow the app's theme, not the map behind them.
        Box(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)),
        )
        Column(
            modifier = topInsets.padding(Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            TopControls(trip.name, state.type, actions)
            if (!state.online) {
                WarningBanner(
                    when (val minutes = trip.newestMinutes) {
                        null -> stringResource(R.string.no_signal)
                        0 -> stringResource(R.string.no_signal_recent)
                        else -> stringResource(R.string.no_signal_positions, minutes)
                    },
                )
            }
            if (mapState.tilesFailed) {
                Surface(shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp) {
                    TextButton(onClick = mapState::retryTiles) {
                        Text(stringResource(R.string.map_unavailable))
                    }
                }
            }
        }
        bottom()
    }
}

internal fun pins(trip: MapTrip, candidate: Place?): List<MapPin> =
    listOfNotNull(
        trip.destination?.let {
            MapPin(
                id = "destination",
                point = GeoPoint(it.lat, it.lng),
                name = it.name,
                kind = PinKind.DESTINATION,
            )
        },
        candidate?.let {
            MapPin(
                id = "candidate",
                point = GeoPoint(it.lat, it.lng),
                name = it.title,
                kind = PinKind.CANDIDATE,
            )
        },
    ) + trip.members.mapNotNull { member ->
        MapPin(
            id = member.uid,
            point = member.point ?: return@mapNotNull null,
            name = member.name,
            color = member.color,
            kind = if (member.isMe) PinKind.ME else PinKind.MEMBER,
            stale = member.stale,
        )
    }

@Composable
private fun TopControls(title: String, type: MapType, actions: MapActions) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(R.drawable.ic_arrow_back, R.string.back, actions.onBack)
        Box(Modifier.weight(1f)) {
            Surface(shape = RoundedCornerShape(24.dp), shadowElevation = 2.dp) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = Spacing.m, vertical = 12.dp)
                        .semantics { heading() },
                )
            }
        }
        MapTypeButton(type, actions.onType)
    }
}

@Composable
private fun MapTypeButton(type: MapType, onType: (MapType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundButton(R.drawable.ic_layers, R.string.map_type, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MapType.available.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = Spacing.xs)) {
                            Text(stringResource(option.label()))
                            Text(
                                text = stringResource(
                                    if (option == MapType.STANDARD) R.string.map_type_offline
                                    else R.string.map_type_online,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = { RadioButton(selected = option == type, onClick = null) },
                    onClick = {
                        open = false
                        onType(option)
                    },
                )
            }
        }
    }
}

private fun MapType.label(): Int = when (this) {
    MapType.STANDARD -> R.string.map_type_standard
    MapType.SATELLITE -> R.string.map_type_satellite
    MapType.GOOGLE -> R.string.map_type_google
    MapType.GOOGLE_SATELLITE -> R.string.map_type_google_satellite
}

@Composable
private fun BottomControls(trip: MapTrip, state: MapUiState, mapState: TripMapState) {
    val points = pins(trip, candidate = null).map { it.point }
    Box(Modifier.fillMaxWidth()) {
        RoundButton(
            icon = R.drawable.ic_show_all,
            label = R.string.map_fit,
            onClick = { mapState.show(points) },
            enabled = points.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(Spacing.s),
        )
    }
    MapAttribution(state.type)
}

@Composable
private fun RoundButton(
    icon: Int,
    label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        shadowElevation = 2.dp,
        modifier = modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(label),
                modifier = Modifier.alpha(if (enabled) 1f else 0.4f),
            )
        }
    }
}
