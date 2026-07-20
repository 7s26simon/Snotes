package com.snotes.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository private constructor(private val context: Context) {

    val biometricLockEnabled: Flow<Boolean> =
        context.dataStore.data.map { it[BIOMETRIC_LOCK] ?: false }

    /** Minutes of inactivity before the app re-locks. 0 means lock immediately. */
    val autoLockMinutes: Flow<Int> =
        context.dataStore.data.map { it[AUTO_LOCK_MINUTES] ?: 0 }

    /** Theme preference: [THEME_SYSTEM], [THEME_LIGHT], or [THEME_DARK]. */
    val themeMode: Flow<Int> =
        context.dataStore.data.map { it[THEME_MODE] ?: THEME_SYSTEM }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.dataStore.edit { it[AUTO_LOCK_MINUTES] = minutes }
    }

    suspend fun setThemeMode(mode: Int) {
        context.dataStore.edit { it[THEME_MODE] = mode }
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        private val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        private val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        private val THEME_MODE = intPreferencesKey("theme_mode")

        @Volatile
        private var INSTANCE: SettingsRepository? = null

        fun get(context: Context): SettingsRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
