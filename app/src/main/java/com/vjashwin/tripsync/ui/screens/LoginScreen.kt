package com.vjashwin.tripsync.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.SetupProblem
import com.vjashwin.tripsync.ui.theme.TripSyncTheme

@Composable
fun LoginScreen(
    setupProblem: SetupProblem?,
    signingIn: Boolean,
    @StringRes error: Int?,
    onSignIn: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.login_tagline),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(32.dp))

        when {
            setupProblem != null -> Text(
                text = stringResource(setupProblem.message()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )

            signingIn -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))

            else -> Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sign_in_google))
            }
        }

        if (error != null && !signingIn) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@StringRes
private fun SetupProblem.message(): Int = when (this) {
    SetupProblem.NO_CONFIG_FILE -> R.string.setup_no_config_file
    SetupProblem.NO_WEB_CLIENT_ID -> R.string.setup_no_web_client_id
    SetupProblem.NO_DATABASE_URL -> R.string.setup_no_database_url
}

@Preview(showBackground = true)
@Composable
private fun LoginScreenPreview() {
    TripSyncTheme {
        LoginScreen(setupProblem = null, signingIn = false, error = null, onSignIn = {})
    }
}
