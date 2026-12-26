package com.vjashwin.tripsync.ui.screens

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.vjashwin.tripsync.R
import com.vjashwin.tripsync.data.model.UserProfile
import com.vjashwin.tripsync.ui.ProfileState

@Composable
fun HomeScreen(
    profile: ProfileState,
    @StringRes nameError: Int?,
    onRename: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenRoom: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (profile) {
            ProfileState.Loading -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.profile_loading))
            }

            ProfileState.Error -> {
                Text(
                    text = stringResource(R.string.profile_error),
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }

            is ProfileState.Ready ->
                ProfileSummary(profile.profile, nameError, onRename, onOpenRoom)
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onSignOut) { Text(stringResource(R.string.sign_out)) }
    }
}

@Composable
private fun ProfileSummary(
    profile: UserProfile,
    @StringRes nameError: Int?,
    onRename: (String) -> Unit,
    onOpenRoom: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(72.dp)
            .background(Color(profile.color.toColorInt()), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = profile.name.take(1).uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
        )
    }
    Spacer(Modifier.height(16.dp))
    Text(text = profile.name, style = MaterialTheme.typography.headlineSmall)
    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.name_change)) }
    if (nameError != null) {
        Text(text = stringResource(nameError), color = MaterialTheme.colorScheme.error)
    }
    if (editing) {
        NameDialog(
            current = profile.name,
            onSave = {
                editing = false
                onRename(it)
            },
            onDismiss = { editing = false },
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.profile_colour_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(32.dp))
    Button(onClick = onOpenRoom, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.open_room))
    }
}

@Composable
private fun NameDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current.take(30)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.name_change)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text(stringResource(R.string.name_label)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
