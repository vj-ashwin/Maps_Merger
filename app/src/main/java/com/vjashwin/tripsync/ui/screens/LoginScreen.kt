package com.vjashwin.tripsync.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.SetupProblem
import com.vjashwin.tripsync.ui.components.ScreenPreviews
import com.vjashwin.tripsync.ui.theme.Spacing
import com.vjashwin.tripsync.ui.theme.TripSyncTheme

@Composable
fun LoginScreen(
    setupProblem: SetupProblem?,
    signingIn: Boolean,
    @StringRes error: Int?,
    onSignIn: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.l),
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(colorResource(R.color.ic_launcher_background)),
            )
            Spacer(Modifier.height(Spacing.l))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Spacing.s))
            Text(
                text = stringResource(R.string.login_tagline),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(Spacing.xl))

            when {
                setupProblem != null -> Text(
                    text = stringResource(setupProblem.message()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )

                signingIn -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))

                else -> GoogleButton(onSignIn)
            }

            if (error != null && !signingIn) {
                Spacer(Modifier.height(Spacing.m))
                Text(
                    text = stringResource(error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(Spacing.l))
            Text(
                text = stringResource(R.string.login_privacy),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Google's branding asks for its logo on white, with this border and text colour. */
@Composable
private fun GoogleButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = Color(0xFF1F1F1F),
        ),
        border = BorderStroke(1.dp, Color(0xFF747775)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.sign_in_google))
    }
}

@StringRes
private fun SetupProblem.message(): Int = when (this) {
    SetupProblem.NO_CONFIG_FILE -> R.string.setup_no_config_file
    SetupProblem.NO_WEB_CLIENT_ID -> R.string.setup_no_web_client_id
    SetupProblem.NO_DATABASE_URL -> R.string.setup_no_database_url
}

@ScreenPreviews
@Composable
internal fun LoginPreview() = TripSyncTheme {
    Surface(color = MaterialTheme.colorScheme.background) {
        LoginScreen(setupProblem = null, signingIn = false, error = null, onSignIn = {})
    }
}
