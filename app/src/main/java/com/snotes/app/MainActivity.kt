package com.snotes.app

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.snotes.app.data.SettingsRepository
import com.snotes.app.security.BiometricAuthenticator
import com.snotes.app.ui.BiometricActions
import com.snotes.app.ui.LocalBiometricActions
import com.snotes.app.ui.SnotesNavHost
import com.snotes.app.ui.screens.LockScreen
import com.snotes.app.ui.theme.SnotesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private var lockEnabled by mutableStateOf(false)
    private var autoLockMinutes by mutableStateOf(0)
    private var themeMode by mutableStateOf(SettingsRepository.THEME_SYSTEM)
    private var unlocked by mutableStateOf(false)
    private var authInProgress = false

    /** elapsedRealtime when the app was last backgrounded; 0 before any backgrounding. */
    private var backgroundedAtElapsed = 0L

    /** elapsedRealtime until which screenshot protection is temporarily lifted. */
    private var screenshotAllowedUntilElapsed = 0L

    /** Synchronous cache of the themed window background, read before Compose draws. */
    private val windowBgPrefs by lazy {
        getSharedPreferences("snotes_window", MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Paint the window with the last known theme background straight away, so a
        // cold start never flashes the wrong colour before Compose draws.
        windowBgPrefs.getInt(KEY_WINDOW_BG, 0).let { cached ->
            if (cached != 0) window.setBackgroundDrawable(ColorDrawable(cached))
        }

        applySecureFlag()
        enableEdgeToEdge()

        // Keep the lock preferences in sync.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val settings = SettingsRepository.get(this@MainActivity)
                combine(
                    settings.biometricLockEnabled,
                    settings.autoLockMinutes,
                    settings.themeMode
                ) { enabled, minutes, theme -> Triple(enabled, minutes, theme) }
                    .collect { (enabled, minutes, theme) ->
                        lockEnabled = enabled
                        autoLockMinutes = minutes
                        themeMode = theme
                        if (!enabled) unlocked = true
                    }
            }
        }

        setContent {
            val darkTheme = when (themeMode) {
                SettingsRepository.THEME_LIGHT -> false
                SettingsRepository.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            SnotesTheme(darkTheme = darkTheme) {
                val background = MaterialTheme.colorScheme.background
                // Keep the window background in step with the theme, so nothing white
                // can show through during activity/navigation transitions.
                LaunchedEffect(background) {
                    val argb = background.toArgb()
                    window.setBackgroundDrawable(ColorDrawable(argb))
                    // Cache it so the next cold start can paint the right colour
                    // before Compose has drawn anything.
                    windowBgPrefs.edit().putInt(KEY_WINDOW_BG, argb).apply()
                }
                val actions = BiometricActions(
                    isAvailable = { BiometricAuthenticator.canAuthenticate(this) },
                    confirm = { title, subtitle, onSuccess ->
                        runBiometric(title, subtitle, onSuccess)
                    },
                    allowScreenshotsTemporarily = { allowScreenshotsTemporarily() }
                )
                // Opaque themed backstop behind every screen and transition.
                Surface(modifier = Modifier.fillMaxSize(), color = background) {
                    CompositionLocalProvider(LocalBiometricActions provides actions) {
                        val showLock = lockEnabled && !unlocked
                        if (showLock) {
                            LockScreen(onUnlock = { promptUnlock() })
                            LaunchedEffect(Unit) { promptUnlock() }
                        } else {
                            SnotesNavHost()
                        }
                    }
                }
            }
        }
    }

    private fun promptUnlock() {
        // If the device can no longer authenticate, don't lock the user out.
        if (!BiometricAuthenticator.canAuthenticate(this)) {
            unlocked = true
            return
        }
        runBiometric(
            title = "Unlock Snotes",
            subtitle = "Authenticate to access your notes",
            onSuccess = { unlocked = true }
        )
    }

    /** Runs a biometric prompt, guarding auto-lock so the prompt isn't seen as backgrounding. */
    private fun runBiometric(title: String, subtitle: String, onSuccess: () -> Unit) {
        if (authInProgress) return
        if (!BiometricAuthenticator.canAuthenticate(this)) {
            // Nothing to authenticate with: proceed rather than block the action.
            onSuccess()
            return
        }
        authInProgress = true
        BiometricAuthenticator.authenticate(
            activity = this,
            title = title,
            subtitle = subtitle,
            onSuccess = {
                authInProgress = false
                onSuccess()
            },
            onError = { authInProgress = false }
        )
    }

    private fun allowScreenshotsTemporarily() {
        runBiometric(
            title = "Allow screenshots",
            subtitle = "Confirm to allow screenshots for 1 minute"
        ) {
            screenshotAllowedUntilElapsed = SystemClock.elapsedRealtime() + SCREENSHOT_WINDOW_MS
            applySecureFlag()
            Toast.makeText(this, "Screenshots allowed for 1 minute", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                delay(SCREENSHOT_WINDOW_MS)
                if (SystemClock.elapsedRealtime() >= screenshotAllowedUntilElapsed) {
                    applySecureFlag()
                    Toast.makeText(this@MainActivity, "Screenshot protection re-enabled", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** Adds or clears FLAG_SECURE based on whether the temporary screenshot window is active. */
    private fun applySecureFlag() {
        val allowed = SystemClock.elapsedRealtime() < screenshotAllowedUntilElapsed
        if (allowed) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStart() {
        super.onStart()
        if (authInProgress) return
        // Re-lock if the inactivity timeout has elapsed since backgrounding.
        if (lockEnabled) {
            val idle = SystemClock.elapsedRealtime() - backgroundedAtElapsed
            if (idle >= autoLockMinutes * 60_000L) unlocked = false
        }
    }

    override fun onStop() {
        super.onStop()
        if (authInProgress) return
        backgroundedAtElapsed = SystemClock.elapsedRealtime()
        // Lock immediately on background when the timeout is "Immediately".
        if (lockEnabled && autoLockMinutes == 0) unlocked = false
    }

    private companion object {
        const val SCREENSHOT_WINDOW_MS = 60_000L
        const val KEY_WINDOW_BG = "window_background_argb"
    }
}
