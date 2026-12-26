package com.vjashwin.tripsync

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.vjashwin.tripsync.ui.SessionViewModel
import com.vjashwin.tripsync.ui.TripSyncNavHost
import com.vjashwin.tripsync.ui.theme.TripSyncTheme

class MainActivity : ComponentActivity() {
    private val sessionViewModel: SessionViewModel by viewModels {
        SessionViewModel.factory((application as TripSyncApp).backend)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A recreated activity still holds the old intent; only handle a link once.
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            TripSyncTheme {
                // Each screen handles its own insets, so the map can fill the whole display.
                Surface(color = MaterialTheme.colorScheme.background) {
                    TripSyncNavHost(sessionViewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ((application as TripSyncApp).backend as? Backend.Ready)?.sharing?.resume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    // Links come from outside the app: check them here, and ask before joining.
    private fun handleIntent(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.getStringExtra(EXTRA_MAP_CODE)?.let(sessionViewModel::openMap)
        if (intent.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val path = uri.pathSegments
        if (uri.host == BuildConfig.JOIN_HOST && path.size == 2 && path[0] == "join") {
            sessionViewModel.openLink(path[1])
        }
    }

    companion object {
        /** Set by the notifications: the trip whose map to open. */
        const val EXTRA_MAP_CODE = "com.vjashwin.tripsync.MAP_CODE"
    }
}
