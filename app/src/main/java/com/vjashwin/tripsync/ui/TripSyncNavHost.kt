package com.vjashwin.tripsync.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vjashwin.tripsync.Backend
import com.vjashwin.tripsync.TripSyncApp
import com.vjashwin.tripsync.ui.screens.HomeScreen
import com.vjashwin.tripsync.ui.screens.LoginScreen
import com.vjashwin.tripsync.ui.screens.RoomScreen

private object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val ROOM = "room"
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
                    factory = RoomViewModel.factory(backend.rooms, profile),
                )
                val roomState by room.state.collectAsStateWithLifecycle()
                RoomScreen(
                    state = roomState,
                    uid = profile.uid,
                    onCreate = room::create,
                    onJoin = room::join,
                    onLeave = { room.leave(it) },
                    onEndTrip = { room.endTrip(it) },
                    onRetry = room::load,
                    onForget = room::forgetRoom,
                    onBack = { navController.popBackStack() },
                )
            }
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
