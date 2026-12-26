package com.vjashwin.tripsync

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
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
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            TripSyncTheme {
                Scaffold { innerPadding ->
                    TripSyncNavHost(sessionViewModel, Modifier.padding(innerPadding))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    // Links come from outside the app: check them here, and ask before joining.
    private fun handleLink(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri = intent.data ?: return
        val path = uri.pathSegments
        if (uri.host == BuildConfig.JOIN_HOST && path.size == 2 && path[0] == "join") {
            sessionViewModel.openLink(path[1])
        }
    }
}
