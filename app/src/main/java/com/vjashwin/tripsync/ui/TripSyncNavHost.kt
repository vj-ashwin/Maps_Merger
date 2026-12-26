package com.vjashwin.tripsync.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.currentBackStackEntryAsState
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.ui.screens.ConfirmDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.TripSyncApp
import com.vjashwin.tripsync.ui.screens.HomeScreen
import com.vjashwin.tripsync.ui.screens.LoginScreen
import com.vjashwin.tripsync.ui.screens.MapScreen
import com.vjashwin.tripsync.ui.screens.RoomScreen

private object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val ROOM = "room"
    const val MAP = "map/{code}"

    fun map(code: String) = "map/$code"
}

@Composable
fun TripSyncNavHost(viewModel: SessionViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val context = LocalContext.current
    val startRoute = remember { if (state.signedIn) Routes.HOME else Routes.LOGIN }

    NavHost(navController = navController, startDestination = startRoute, modifier = modifier) {
        composable(Routes.LOGIN) {
            LoginScreen(
                setupProblem = state.setupProblem,
                signingIn = state.signingIn,
                error = state.signInError,
                onSignIn = { viewModel.signIn(context) },
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                profile = state.profile,
                nameError = state.nameError,
                onRename = viewModel::rename,
                onRetry = viewModel::retryProfile,
                onOpenRoom = { navController.navigate(Routes.ROOM) { launchSingleTop = true } },
                onSignOut = { viewModel.signOut(context) },
            )
        }
        composable(Routes.ROOM) {
            val profile = (state.profile as? ProfileState.Ready)?.profile
            val backend = (context.applicationContext as TripSyncApp).backend as? Backend.Ready
            if (profile != null && backend != null) {
                // Scoped to this destination, so signing out discards it.
                val room: RoomViewModel = viewModel(
                    factory = RoomViewModel.factory(backend.rooms, profile, backend.sharing),
                )
                val roomState by room.state.collectAsStateWithLifecycle()
                val sharingCode by room.sharingCode.collectAsStateWithLifecycle()
                RoomScreen(
                    state = roomState,
                    sharingCode = sharingCode,
                    onStopSharing = room::stopSharing,
                    uid = profile.uid,
                    parseCode = backend.rooms.codes::parse,
                    onCreate = room::create,
                    onJoin = room::join,
                    onOpenMap = { code ->
                        navController.navigate(Routes.map(code)) { launchSingleTop = true }
                    },
                    onOpen = room::openTrip,
                    onShowCreate = room::showCreate,
                    onBackToList = room::backToList,
                    onLeave = { room.leave(it) },
                    onEndTrip = { room.endTrip(it) },
                    onRefresh = room::refresh,
                    onRetry = room::retry,
                    onForget = room::forgetRoom,
                    onBack = { navController.popBackStack() },
                )
                state.pendingCode?.let { code ->
                    // Wait until the current trip has loaded, so joining is not ignored.
                    if (!roomState.busy) {
                        ConfirmDialog(
                            title = R.string.room_join,
                            body = stringResource(R.string.room_join_confirm, code),
                            onConfirm = {
                                viewModel.clearPendingCode()
                                room.join(code)
                            },
                            onDismiss = viewModel::clearPendingCode,
                        )
                    }
                }
            }
        }
        composable(Routes.MAP) { entry ->
            val profile = (state.profile as? ProfileState.Ready)?.profile
            val backend = (context.applicationContext as TripSyncApp).backend as? Backend.Ready
            val code = entry.arguments?.getString("code")
            if (profile != null && backend != null && code != null) {
                val map: MapViewModel = viewModel(
                    factory = MapViewModel.factory(
                        backend.rooms,
                        backend.locations,
                        backend.sharing,
                        backend.places,
                        code,
                        profile.uid,
                    ),
                )
                val content by map.content.collectAsStateWithLifecycle()
                val sharingCode by map.sharingCode.collectAsStateWithLifecycle()
                val online by map.online.collectAsStateWithLifecycle()
                val destinationState by map.destination.collectAsStateWithLifecycle()
                MapScreen(
                    content = content,
                    uid = profile.uid,
                    online = online,
                    destinationState = destinationState,
                    onSearch = map::search,
                    onClearSearch = map::clearSearch,
                    onSetDestination = { map.setDestination(it) },
                    onClearDestination = { map.clearDestination() },
                    sharingHere = sharingCode == code,
                    sharingElsewhere = sharingCode?.takeIf { it != code }?.let(map::tripName),
                    onStartSharing = map::startSharing,
                    onStopSharing = map::stopSharing,
                    onRetry = map::load,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

    // A join link opens the trip screen once the profile is ready.
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    LaunchedEffect(state.pendingCode, state.profile, route) {
        if (state.pendingCode != null && state.profile is ProfileState.Ready && route == Routes.HOME) {
            navController.navigate(Routes.ROOM) { launchSingleTop = true }
        }
    }

    // Keep the screen in step with the session and clear the back stack when it changes.
    LaunchedEffect(state.signedIn) {
        val current = navController.currentDestination?.route ?: return@LaunchedEffect
        if (state.signedIn == (current != Routes.LOGIN)) return@LaunchedEffect
        navController.navigate(if (state.signedIn) Routes.HOME else Routes.LOGIN) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
}
