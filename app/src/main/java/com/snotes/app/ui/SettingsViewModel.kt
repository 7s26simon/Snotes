package com.snotes.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snotes.app.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = SettingsRepository.get(app)

    val biometricLockEnabled: StateFlow<Boolean> = repo.biometricLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val autoLockMinutes: StateFlow<Int> = repo.autoLockMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val themeMode: StateFlow<Int> = repo.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.THEME_SYSTEM)

    fun setBiometricLockEnabled(enabled: Boolean) =
        viewModelScope.launch { repo.setBiometricLockEnabled(enabled) }

    fun setAutoLockMinutes(minutes: Int) =
        viewModelScope.launch { repo.setAutoLockMinutes(minutes) }

    fun setThemeMode(mode: Int) =
        viewModelScope.launch { repo.setThemeMode(mode) }
}
