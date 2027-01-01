package com.example.data.local

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vaultguard_ui_prefs"
)

data class VaultUserPrefs(
    val isDarkTheme: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val isScreenshotBlockEnabled: Boolean = false,
    val languageTag: String = ""
)

interface VaultPreferenceSource {
    val preferences: Flow<VaultUserPrefs>
    suspend fun setDarkTheme(enabled: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setAutoLockSeconds(seconds: Int)
    suspend fun setScreenshotBlockEnabled(enabled: Boolean)
    suspend fun setLanguageTag(tag: String)
}

class DataStoreVaultPreferences(
    private val context: Context
) : VaultPreferenceSource {

    private val defaultScreenshotBlock: Boolean = !isRunningOnEmulator()

    override val preferences: Flow<VaultUserPrefs> = context.vaultPrefsDataStore.data
        .map { prefs ->
            VaultUserPrefs(
                isDarkTheme = prefs[KEY_DARK_THEME] ?: false,
                isAppLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
                autoLockSeconds = prefs[KEY_AUTO_LOCK_SECONDS] ?: 60,
                isScreenshotBlockEnabled = prefs[KEY_SCREENSHOT_BLOCK] ?: defaultScreenshotBlock,
                languageTag = prefs[KEY_LANGUAGE_TAG] ?: ""
            )
        }

    override suspend fun setDarkTheme(enabled: Boolean) {
        context.vaultPrefsDataStore.edit { prefs ->
            prefs[KEY_DARK_THEME] = enabled
        }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        context.vaultPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = enabled
        }
    }

    override suspend fun setAutoLockSeconds(seconds: Int) {
        context.vaultPrefsDataStore.edit { prefs ->
            prefs[KEY_AUTO_LOCK_SECONDS] = seconds
        }
    }

    override suspend fun setScreenshotBlockEnabled(enabled: Boolean) {
        context.vaultPrefsDataStore.edit { prefs ->
            prefs[KEY_SCREENSHOT_BLOCK] = enabled
        }
    }

    override suspend fun setLanguageTag(tag: String) {
        context.vaultPrefsDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE_TAG] = tag
        }
    }

    companion object {
        private val KEY_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("is_app_lock_enabled")
        private val KEY_AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        private val KEY_SCREENSHOT_BLOCK = booleanPreferencesKey("is_screenshot_block_enabled")
        private val KEY_LANGUAGE_TAG = stringPreferencesKey("language_tag")

        fun isRunningOnEmulator(): Boolean {
            return (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
                Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.HARDWARE.contains("goldfish") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.HARDWARE.contains("cutf") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for") ||
                Build.MANUFACTURER.contains("Genymotion") ||
                Build.PRODUCT.contains("sdk_gphone") ||
                Build.PRODUCT.contains("sdk") ||
                Build.PRODUCT.contains("emulator") ||
                Build.PRODUCT.contains("simulator")
        }
    }
}
