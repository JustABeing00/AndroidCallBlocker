package com.yash.caller.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.yash.caller.core.model.ProtectionSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

private val Context.callerDataStore: DataStore<Preferences> by preferencesDataStore(name = "caller_settings")

/**
 * Persistent protection preferences (DataStore).
 * The three rule toggles default to enabled; they only take effect once [ProtectionSettings.activated]
 * is set from the onboarding flow.
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.callerDataStore

    private object Keys {
        val ACTIVATED = booleanPreferencesKey("protection_activated")
        val BLOCK_UNKNOWN = booleanPreferencesKey("block_unknown")
        val BLOCK_PRIVATE = booleanPreferencesKey("block_private")
        val BLOCK_SPAM = booleanPreferencesKey("block_spam")
    }

    val settings: Flow<ProtectionSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            ProtectionSettings(
                activated = prefs[Keys.ACTIVATED] ?: false,
                blockUnknown = prefs[Keys.BLOCK_UNKNOWN] ?: true,
                blockPrivate = prefs[Keys.BLOCK_PRIVATE] ?: true,
                blockSpam = prefs[Keys.BLOCK_SPAM] ?: true,
            )
        }

    /**
     * Blocking read used by the screening service. Bounded by [timeoutMillis] so a slow disk
     * can never push the service past Android's five-second screening deadline.
     * Returns `null` on timeout; the caller then fails open.
     */
    fun awaitSnapshot(timeoutMillis: Long): ProtectionSettings? = runBlocking {
        withTimeoutOrNull(timeoutMillis) { settings.first() }
    }

    suspend fun setActivated(value: Boolean) = dataStore.edit { it[Keys.ACTIVATED] = value }

    suspend fun setBlockUnknown(value: Boolean) = dataStore.edit { it[Keys.BLOCK_UNKNOWN] = value }

    suspend fun setBlockPrivate(value: Boolean) = dataStore.edit { it[Keys.BLOCK_PRIVATE] = value }

    suspend fun setBlockSpam(value: Boolean) = dataStore.edit { it[Keys.BLOCK_SPAM] = value }
}
