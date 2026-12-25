package com.vjashwin.tripsync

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
        setContent {
            TripSyncTheme {
                Scaffold { innerPadding ->
                    TripSyncNavHost(sessionViewModel, Modifier.padding(innerPadding))
                }
            }
        }
    }
}
