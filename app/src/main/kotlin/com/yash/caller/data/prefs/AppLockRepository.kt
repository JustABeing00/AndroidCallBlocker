package com.yash.caller.data.prefs

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yash.caller.core.lock.LockoutPolicy
import com.yash.caller.core.lock.PinHasher
import com.yash.caller.core.lock.PinVerification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/** Persisted state of the optional app lock. The PIN hash/salt never leave the DataStore file. */
data class AppLockSettings(
    val enabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val pinLength: Int = 0,
    val failedAttempts: Int = 0,
    val cooldownUntilMs: Long = 0L,
)

/**
 * Stores the app-lock PIN as a salted PBKDF2 hash and tracks wrong attempts / cooldowns.
 * Whether the app is currently unlocked lives only in memory (see the ViewModel), so a new
 * process always starts locked.
 */
class AppLockRepository(context: Context) {

    private val dataStore = context.applicationContext.callerDataStore

    private object Keys {
        val ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC = booleanPreferencesKey("app_lock_biometric")
        val PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val PIN_LENGTH = intPreferencesKey("app_lock_pin_length")
        val FAILED = intPreferencesKey("app_lock_failed_attempts")
        val COOLDOWN = longPreferencesKey("app_lock_cooldown_until_ms")
    }

    val settings: Flow<AppLockSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            AppLockSettings(
                enabled = prefs[Keys.ENABLED] ?: false,
                biometricEnabled = prefs[Keys.BIOMETRIC] ?: true,
                pinLength = prefs[Keys.PIN_LENGTH] ?: 0,
                failedAttempts = prefs[Keys.FAILED] ?: 0,
                cooldownUntilMs = prefs[Keys.COOLDOWN] ?: 0L,
            )
        }

    /** Turns the lock on with a fresh salt + hash for [pin]. */
    suspend fun enable(pin: String, biometricEnabled: Boolean) {
        val salt = PinHasher.newSalt()
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
        dataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[Keys.PIN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
            prefs[Keys.PIN_LENGTH] = pin.length
            prefs[Keys.ENABLED] = true
            prefs[Keys.BIOMETRIC] = biometricEnabled
            prefs[Keys.FAILED] = 0
            prefs[Keys.COOLDOWN] = 0L
        }
    }

    /** Replaces the PIN with a fresh salt + hash while the lock stays enabled. */
    suspend fun changePin(pin: String) {
        val salt = PinHasher.newSalt()
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
        dataStore.edit { prefs ->
            if (prefs[Keys.ENABLED] != true) return@edit
            prefs[Keys.PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[Keys.PIN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
            prefs[Keys.PIN_LENGTH] = pin.length
            prefs[Keys.FAILED] = 0
            prefs[Keys.COOLDOWN] = 0L
        }
    }

    /** Turns the lock off and erases the PIN material entirely. */
    suspend fun disable() {
        dataStore.edit { prefs ->
            prefs[Keys.ENABLED] = false
            prefs.remove(Keys.PIN_HASH)
            prefs.remove(Keys.PIN_SALT)
            prefs.remove(Keys.PIN_LENGTH)
            prefs[Keys.FAILED] = 0
            prefs[Keys.COOLDOWN] = 0L
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) = dataStore.edit { prefs ->
        prefs[Keys.BIOMETRIC] = enabled
    }

    suspend fun clearFailures() = dataStore.edit { prefs ->
        prefs[Keys.FAILED] = 0
        prefs[Keys.COOLDOWN] = 0L
    }

    /**
     * Checks [pin] against the stored hash. Wrong attempts and cooldowns are persisted inside
     * the same DataStore transaction so they cannot be lost by killing the app.
     */
    suspend fun verifyPin(pin: String, nowMs: Long = System.currentTimeMillis()): PinVerification {
        var result: PinVerification = PinVerification.NotConfigured
        dataStore.edit { prefs ->
            val saltB64 = prefs[Keys.PIN_SALT]
            val hashB64 = prefs[Keys.PIN_HASH]
            result = if (saltB64 == null || hashB64 == null) {
                PinVerification.NotConfigured
            } else {
                val failed = prefs[Keys.FAILED] ?: 0
                val cooldownUntil = prefs[Keys.COOLDOWN] ?: 0L
                if (LockoutPolicy.isCoolingDown(cooldownUntil, nowMs)) {
                    PinVerification.CoolingDown(cooldownUntil - nowMs)
                } else {
                    val salt = Base64.decode(saltB64, Base64.NO_WRAP)
                    val expected = Base64.decode(hashB64, Base64.NO_WRAP)
                    if (PinHasher.verify(pin, salt, expected)) {
                        prefs[Keys.FAILED] = 0
                        prefs[Keys.COOLDOWN] = 0L
                        PinVerification.Success
                    } else {
                        val next = LockoutPolicy.onFailure(failed, nowMs)
                        prefs[Keys.FAILED] = next.failedAttempts
                        prefs[Keys.COOLDOWN] = next.cooldownUntilMs
                        PinVerification.Wrong(
                            attemptsLeft = LockoutPolicy.attemptsUntilCooldown(next.failedAttempts),
                            cooldownUntilMs = next.cooldownUntilMs,
                        )
                    }
                }
            }
        }
        return result
    }
}
