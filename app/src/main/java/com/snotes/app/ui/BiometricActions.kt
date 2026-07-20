package com.snotes.app.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Activity-backed security capabilities made available to Compose screens.
 *
 * - [isAvailable] reports whether the device can perform biometric / device-credential auth.
 * - [confirm] shows a biometric prompt and invokes the callback only on success. When no
 *   authentication is available it proceeds immediately so the user is never locked out.
 * - [allowScreenshotsTemporarily] authenticates, then lifts screenshot protection for one minute.
 */
class BiometricActions(
    val isAvailable: () -> Boolean,
    val confirm: (title: String, subtitle: String, onSuccess: () -> Unit) -> Unit,
    val allowScreenshotsTemporarily: () -> Unit
)

val LocalBiometricActions = staticCompositionLocalOf<BiometricActions> {
    error("BiometricActions not provided")
}
