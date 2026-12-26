package com.vjashwin.tripsync.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.TripSyncApp
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.ui.components.AppScreen
import com.vjashwin.tripsync.ui.components.ConfirmDialog
import com.vjashwin.tripsync.ui.components.LoadingContent
import com.vjashwin.tripsync.ui.components.MessageContent
import com.vjashwin.tripsync.ui.components.NoticeEffect
import com.vjashwin.tripsync.ui.screens.CreateTripScreen
import com.vjashwin.tripsync.ui.screens.LoginScreen
import com.vjashwin.tripsync.ui.screens.MapActions
import com.vjashwin.tripsync.ui.screens.MapScreen
import com.vjashwin.tripsync.ui.screens.TripScreen
import com.vjashwin.tripsync.ui.screens.TripsScreen

private object Routes {
    const val LOGIN = "login"
    const val TRIPS = "trips"
    const val CREATE = "trips/create"
    const val TRIP = "trip/{code}"
    const val MAP = "trip/{code}/map"

    fun trip(code: String) = "trip/$code"
    fun map(code: String) = "trip/$code/map"
}

private val NavBackStackEntry.code get() = arguments?.getString("code").orEmpty()

/** Ignores a second tap on Back, which would otherwise remove the trip list. */
private fun NavController.back() {
    if (previousBackStackEntry != null) popBackStack()
}

private fun NavController.openTrip(code: String) = navigate(Routes.trip(code)) {
    popUpTo(Routes.TRIPS)
    launchSingleTop = true
}

private fun NavController.openMap(code: String) = navigate(Routes.map(code)) {
    launchSingleTop = true
}

@Composable
fun TripSyncNavHost(session: SessionViewModel) {
    val state by session.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val context = LocalContext.current
    val backend = (context.applicationContext as TripSyncApp).backend as? Backend.Ready
    val startRoute = remember { if (state.signedIn) Routes.TRIPS else Routes.LOGIN }

    NavHost(navController = navController, startDestination = startRoute) {
        composable(Routes.LOGIN) {
            LoginScreen(
                setupProblem = state.setupProblem,
                signingIn = state.signingIn,
                error = state.signInError,
                onSignIn = { session.signIn(context) },
            )
        }
        composable(Routes.TRIPS) {
            if (backend != null) TripsRoute(state, session, backend, navController)
        }
        composable(Routes.CREATE) { entry ->
            WithProfile(state, session, backend, navController) { ready, profile ->
                // The list owns creating and joining, and is always below this screen.
                val list = remember(entry) { navController.getBackStackEntry(Routes.TRIPS) }
                val trips: TripsViewModel = viewModel(
                    viewModelStoreOwner = list,
                    factory = TripsViewModel.factory(ready, profile.uid),
                )
                val tripsState by trips.state.collectAsStateWithLifecycle()
                OpenNewTrip(tripsState.opened, trips, navController)
                CreateTripScreen(
                    busy = tripsState.busy,
                    error = tripsState.inputError,
                    onCreate = { trips.create(it, profile) },
                    onInputChanged = trips::clearInputError,
                    onBack = navController::back,
                )
            }
        }
        composable(Routes.TRIP) { entry ->
            WithProfile(state, session, backend, navController) { ready, profile ->
                val trip: TripViewModel = viewModel(
                    factory = TripViewModel.factory(ready, entry.code, profile),
                )
                val tripState by trip.state.collectAsStateWithLifecycle()
                LaunchedEffect(tripState.closed) {
                    if (tripState.closed) navController.popBackStack(Routes.TRIPS, false)
                }
                TripScreen(
                    state = tripState,
                    code = entry.code,
                    uid = profile.uid,
                    onOpenMap = { navController.openMap(entry.code) },
                    onLeave = trip::leave,
                    onEndTrip = trip::endTrip,
                    onStopSharing = trip::stopSharing,
                    onRefresh = trip::refresh,
                    onRetry = trip::load,
                    onForget = trip::forget,
                    onNoticeShown = trip::noticeShown,
                    onBack = navController::back,
                )
            }
        }
        composable(Routes.MAP) { entry ->
            WithProfile(state, session, backend, navController) { ready, profile ->
                val map: MapViewModel = viewModel(
                    factory = MapViewModel.factory(context, ready, entry.code, profile.uid),
                )
                val mapState by map.state.collectAsStateWithLifecycle()
                val actions = remember(map) {
                    MapActions(
                        onBack = navController::back,
                        onShowTrips = { navController.popBackStack(Routes.TRIPS, false) },
                        onRetry = map::load,
                        onType = map::setType,
                        onSelect = map::select,
                        onPropose = map::propose,
                        onDropCandidate = map::dropCandidate,
                        onSaveCandidate = map::saveCandidate,
                        onClearDestination = map::clearDestination,
                        onSearch = map::search,
                        onClearSearch = map::clearSearch,
                        onStartSharing = map::startSharing,
                        onStopSharing = map::stopSharing,
                        onNoticeShown = map::noticeShown,
                    )
                }
                MapScreen(mapState, actions)
            }
        }
    }

    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val canOpen = state.profile is ProfileState.Ready && route != null && route != Routes.LOGIN

    // A join link is confirmed on the trip list.
    LaunchedEffect(state.pendingCode, canOpen) {
        if (state.pendingCode != null && canOpen) navController.popBackStack(Routes.TRIPS, false)
    }
    LaunchedEffect(state.pendingMap, canOpen) {
        val code = state.pendingMap
        if (code == null || !canOpen) return@LaunchedEffect
        session.clearPendingMap()
        if (route != Routes.MAP || entry?.code != code) {
            navController.popBackStack(Routes.TRIPS, false)
            navController.openMap(code)
        }
    }

    // Keep the screen in step with the session and clear the back stack when it changes.
    LaunchedEffect(state.signedIn) {
        val current = navController.currentDestination?.route ?: return@LaunchedEffect
        if (state.signedIn == (current != Routes.LOGIN)) return@LaunchedEffect
        navController.navigate(if (state.signedIn) Routes.TRIPS else Routes.LOGIN) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
}

@Composable
private fun TripsRoute(
    state: SessionUiState,
    session: SessionViewModel,
    backend: Backend.Ready,
    navController: NavController,
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val profile = (state.profile as? ProfileState.Ready)?.profile
    val trips: TripsViewModel? = profile?.let {
        viewModel(factory = TripsViewModel.factory(backend, it.uid))
    }
    val tripsState = trips?.state?.collectAsStateWithLifecycle()?.value ?: TripsUiState()

    NoticeEffect(state.nameError, snackbar, session::nameErrorShown)
    if (trips != null) OpenNewTrip(tripsState.opened, trips, navController)
    TripsScreen(
        profile = state.profile,
        state = tripsState,
        snackbar = snackbar,
        parseCode = backend.rooms.codes::parse,
        onOpen = navController::openTrip,
        onOpenMap = navController::openMap,
        onCreate = {
            trips?.clearInputError()
            navController.navigate(Routes.CREATE) { launchSingleTop = true }
        },
        onJoin = { code -> if (profile != null) trips?.join(code, profile) },
        onInputChanged = { trips?.clearInputError() },
        onRefresh = { trips?.refresh() },
        onNoticeShown = { trips?.noticeShown() },
        onStopSharing = { trips?.stopSharing() },
        onRetryProfile = session::retryProfile,
        onRename = session::rename,
        onSignOut = { session.signOut(context) },
    )

    val code = state.pendingCode
    if (code != null && profile != null && trips != null && !tripsState.busy) {
        ConfirmDialog(
            title = R.string.room_join,
            body = stringResource(R.string.room_join_confirm, code),
            onConfirm = {
                session.clearPendingCode()
                trips.join(code, profile, fromLink = true)
            },
            onDismiss = session::clearPendingCode,
        )
    }
}

/** Opens a trip that was just created or joined. */
@Composable
private fun OpenNewTrip(code: String?, trips: TripsViewModel, navController: NavController) {
    LaunchedEffect(code) {
        if (code == null) return@LaunchedEffect
        trips.openedShown()
        navController.openTrip(code)
    }
}

/** Android can restore the app on an inner screen before the profile is there. */
@Composable
private fun WithProfile(
    state: SessionUiState,
    session: SessionViewModel,
    backend: Backend.Ready?,
    navController: NavController,
    content: @Composable (Backend.Ready, UserProfile) -> Unit,
) {
    val profile = state.profile
    when {
        backend == null -> Unit
        profile is ProfileState.Ready -> content(backend, profile.profile)
        else -> AppScreen(stringResource(R.string.app_name), onBack = navController::back) {
            if (profile == ProfileState.Error) {
                MessageContent(
                    text = R.string.profile_error,
                    action = R.string.retry,
                    onAction = session::retryProfile,
                    modifier = Modifier.padding(it),
                )
            } else {
                LoadingContent(R.string.profile_loading, Modifier.padding(it))
            }
        }
    }
}
