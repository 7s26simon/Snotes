package com.snotes.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.snotes.app.data.SettingsRepository
import com.snotes.app.ui.LocalBiometricActions
import com.snotes.app.ui.SettingsViewModel

private val AUTO_LOCK_OPTIONS = listOf(0, 1, 2, 5, 10)

private fun autoLockLabel(minutes: Int): String = when (minutes) {
    0 -> "Immediately"
    1 -> "After 1 minute"
    else -> "After $minutes minutes"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel()
) {
    val actions = LocalBiometricActions.current
    val enabled by vm.biometricLockEnabled.collectAsStateWithLifecycle()
    val autoLock by vm.autoLockMinutes.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val available = actions.isAvailable()
    var showAutoLockDialog by remember { mutableStateOf(false) }

    val darkModeOn = when (themeMode) {
        SettingsRepository.THEME_LIGHT -> false
        SettingsRepository.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SectionHeader("Appearance")

            ListItem(
                leadingContent = {
                    Icon(
                        if (darkModeOn) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = null
                    )
                },
                headlineContent = { Text("Dark mode") },
                supportingContent = { Text("Use a dark theme throughout the app.") },
                trailingContent = {
                    Switch(
                        checked = darkModeOn,
                        onCheckedChange = {
                            vm.setThemeMode(
                                if (it) SettingsRepository.THEME_DARK else SettingsRepository.THEME_LIGHT
                            )
                        }
                    )
                }
            )

            HorizontalDivider()
            SectionHeader("Security")

            ListItem(
                leadingContent = { Icon(Icons.Filled.Fingerprint, contentDescription = null) },
                headlineContent = { Text("Require biometric unlock") },
                supportingContent = {
                    Text(
                        if (available) {
                            "Ask for biometrics (or device PIN) to open Snotes."
                        } else {
                            "No biometric or device lock is set up on this device."
                        }
                    )
                },
                trailingContent = {
                    Switch(
                        checked = enabled,
                        enabled = available,
                        onCheckedChange = { vm.setBiometricLockEnabled(it) }
                    )
                }
            )

            ListItem(
                leadingContent = { Icon(Icons.Filled.Timer, contentDescription = null) },
                headlineContent = { Text("Auto-lock") },
                supportingContent = { Text(autoLockLabel(autoLock)) },
                modifier = Modifier.selectable(
                    selected = false,
                    enabled = enabled,
                    onClick = { showAutoLockDialog = true }
                )
            )

            HorizontalDivider()
            SectionHeader("Privacy")

            ListItem(
                leadingContent = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                headlineContent = { Text("Allow screenshots for 1 minute") },
                supportingContent = {
                    Text("Screenshots are normally blocked. Authenticate to allow them briefly.")
                },
                modifier = Modifier.selectable(
                    selected = false,
                    onClick = { actions.allowScreenshotsTemporarily() }
                )
            )

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Your notes are encrypted at rest with AES-256 (SQLCipher). " +
                        "The database key is protected by your device's hardware-backed keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showAutoLockDialog) {
        AutoLockDialog(
            current = autoLock,
            onSelect = {
                vm.setAutoLockMinutes(it)
                showAutoLockDialog = false
            },
            onDismiss = { showAutoLockDialog = false }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun AutoLockDialog(
    current: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-lock after") },
        text = {
            Column {
                AUTO_LOCK_OPTIONS.forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = minutes == current,
                                onClick = { onSelect(minutes) }
                            )
                            .padding(vertical = 12.dp)
                    ) {
                        RadioButton(
                            selected = minutes == current,
                            onClick = { onSelect(minutes) }
                        )
                        Text(
                            text = autoLockLabel(minutes),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
