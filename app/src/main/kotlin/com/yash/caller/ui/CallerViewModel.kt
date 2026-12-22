package com.yash.caller.ui

import android.app.role.RoleManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yash.caller.core.lock.PinVerification
import com.yash.caller.core.model.BlockedCall
import com.yash.caller.core.model.ProtectionSettings
import com.yash.caller.core.model.ProtectionStatus
import com.yash.caller.core.model.protectionStatusOf
import com.yash.caller.di.AppContainer
import com.yash.caller.screening.CallLogCleanupScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the optional app lock (custom PIN + biometrics) shown by the lock screen and settings. */
data class LockUiState(
    val enabled: Boolean = false,
    val locked: Boolean = false,
    val pinLength: Int = 4,
    val biometricEnabled: Boolean = true,
    val biometricAvailable: Boolean = false,
    val cooldownUntilMs: Long = 0L,
    val verifying: Boolean = false,
    val wrongAttemptsLeft: Int? = null,
    /** Session counter incremented on every wrong PIN; drives the shake + input reset. */
    val failures: Int = 0,
)

/** Everything the UI renders. `protectionStatus` is derived, never guessed. */
data class CallerUiState(
    val loaded: Boolean = false,
    val settings: ProtectionSettings = ProtectionSettings(),
    val roleHeld: Boolean = false,
    val roleAvailable: Boolean = true,
    val contactsGranted: Boolean = false,
    val callLogAccessGranted: Boolean = false,
    val recentBlocked: List<BlockedCall> = emptyList(),
    val blockedCalls: List<BlockedCall> = emptyList(),
    val lock: LockUiState = LockUiState(),
) {
    val protectionStatus: ProtectionStatus
        get() = protectionStatusOf(
            activated = settings.activated,
            roleHeld = roleHeld,
            contactsGranted = contactsGranted,
        )
}

private data class SystemStatus(
    val roleHeld: Boolean,
    val roleAvailable: Boolean,
    val contactsGranted: Boolean,
    val callLogAccessGranted: Boolean,
)

/** RAM-only authentication state: a fresh process always starts locked. */
private data class LockRuntime(
    val unlocked: Boolean,
    val verifying: Boolean,
    val wrongAttemptsLeft: Int?,
    val failures: Int,
    val biometricAvailable: Boolean,
)

class CallerViewModel(private val container: AppContainer) : ViewModel() {

    private val systemStatus = MutableStateFlow(readSystemStatus())

    // App lock runtime state. Never persisted: killing the process re-locks the app.
    private val unlocked = MutableStateFlow(false)
    private val verifying = MutableStateFlow(false)
    private val wrongAttemptsLeft = MutableStateFlow<Int?>(null)
    private val lockFailures = MutableStateFlow(0)
    private val biometricAvailable = MutableStateFlow(container.isBiometricAvailable())

    private val baseUi = combine(
        container.settingsRepository.settings,
        systemStatus,
        container.blockedCalls.observeRecent(RECENT_LIMIT),
        container.blockedCalls.observeAll(),
        container.appLock.settings,
    ) { settings, system, recent, all, lock ->
        CallerUiState(
            loaded = true,
            settings = settings,
            roleHeld = system.roleHeld,
            roleAvailable = system.roleAvailable,
            contactsGranted = system.contactsGranted,
            callLogAccessGranted = system.callLogAccessGranted,
            recentBlocked = recent,
            blockedCalls = all,
            lock = LockUiState(
                enabled = lock.enabled,
                pinLength = lock.pinLength.coerceAtLeast(4),
                biometricEnabled = lock.biometricEnabled,
                cooldownUntilMs = lock.cooldownUntilMs,
            ),
        )
    }

    private val lockRuntime = combine(
        unlocked,
        verifying,
        wrongAttemptsLeft,
        lockFailures,
        biometricAvailable,
    ) { isUnlocked, isVerifying, attemptsLeft, failures, bioAvailable ->
        LockRuntime(isUnlocked, isVerifying, attemptsLeft, failures, bioAvailable)
    }

    val uiState: StateFlow<CallerUiState> = combine(baseUi, lockRuntime) { ui, runtime ->
        ui.copy(
            lock = ui.lock.copy(
                locked = ui.lock.enabled && !runtime.unlocked,
                verifying = runtime.verifying,
                wrongAttemptsLeft = runtime.wrongAttemptsLeft,
                failures = runtime.failures,
                biometricAvailable = runtime.biometricAvailable,
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CallerUiState())

    private fun readSystemStatus(): SystemStatus {
        val roleManager = container.roleManager
        val roleAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) ?: false
        val roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) ?: false
        container.contactsRepository.syncPermissionState()
        return SystemStatus(
            roleHeld = roleHeld,
            roleAvailable = roleAvailable,
            contactsGranted = container.contactsRepository.hasPermission(),
            callLogAccessGranted = container.callLogCleaner.hasPermission(),
        )
    }

    /** Re-reads role, permissions and biometric availability. Call on ON_RESUME. */
    fun refreshSystemStatus() {
        biometricAvailable.value = container.isBiometricAvailable()
        val status = readSystemStatus()
        systemStatus.value = status
        // Whenever call-log access is held, sweep away every blocked-call row in the dialer —
        // whoever blocked it (Caller, the Phone app's built-in blocking, or another app). This
        // does not depend on Caller holding the screening role, so it also cleans up after
        // another app was made the default caller-ID/spam app.
        if (status.callLogAccessGranted) purgeDialerBlockedCalls()
    }

    /** Deletes every BLOCKED_TYPE entry from the system call log. No-op without permission. */
    fun purgeDialerBlockedCalls() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { container.callLogCleaner.eraseAllBlocked() }
        }
    }

    fun onCallLogPermissionResult(granted: Boolean) {
        if (granted) CallLogCleanupScheduler.schedule(container.appContext)
        refreshSystemStatus()
    }

    /** True when Caller currently holds the system call-screening role (fresh read). */
    fun currentRoleHeld(): Boolean {
        refreshSystemStatus()
        return systemStatus.value.roleHeld
    }

    fun onContactsPermissionResult(granted: Boolean) {
        refreshSystemStatus()
        if (granted) container.contactsRepository.refreshAsync()
    }

    /**
     * Call after the system call-screening role dialog closes. Refreshes status and finishes
     * onboarding by activating protection once the role is actually held.
     */
    fun onRoleDialogClosed() {
        refreshSystemStatus()
        if (systemStatus.value.roleHeld) activateProtection()
    }

    fun activateProtection() {
        viewModelScope.launch { container.settingsRepository.setActivated(true) }
    }

    fun setBlockUnknown(value: Boolean) {
        viewModelScope.launch { container.settingsRepository.setBlockUnknown(value) }
    }

    fun setBlockPrivate(value: Boolean) {
        viewModelScope.launch { container.settingsRepository.setBlockPrivate(value) }
    }

    fun setBlockSpam(value: Boolean) {
        viewModelScope.launch { container.settingsRepository.setBlockSpam(value) }
    }

    fun clearHistory() {
        viewModelScope.launch { container.blockedCalls.clear() }
    }

    // ---- App lock -------------------------------------------------------------------------

    /** Re-engages the lock when the app leaves the foreground. Only takes effect while enabled. */
    fun lockNow() {
        unlocked.value = false
        verifying.value = false
        wrongAttemptsLeft.value = null
    }

    /** Checks an entered PIN; success unlocks, failure counts toward the cooldown. */
    fun submitPin(pin: String) {
        if (verifying.value) return
        verifying.value = true
        viewModelScope.launch {
            val result = container.appLock.verifyPin(pin)
            verifying.value = false
            when (result) {
                PinVerification.Success -> {
                    wrongAttemptsLeft.value = null
                    unlocked.value = true
                }
                is PinVerification.Wrong -> {
                    lockFailures.value += 1
                    wrongAttemptsLeft.value =
                        if (result.cooldownUntilMs > System.currentTimeMillis()) null else result.attemptsLeft
                }
                is PinVerification.CoolingDown -> {
                    wrongAttemptsLeft.value = null
                }
                PinVerification.NotConfigured -> {
                    // Lock enabled without PIN material (should not happen): never strand the user.
                    unlocked.value = true
                }
            }
        }
    }

    /** Called after the system biometric prompt succeeds. */
    fun onBiometricUnlocked() {
        wrongAttemptsLeft.value = null
        unlocked.value = true
        viewModelScope.launch { container.appLock.clearFailures() }
    }

    /** Enables the lock with a freshly chosen [pin]. Called from the unlocked settings screen. */
    fun enableAppLock(pin: String, useBiometric: Boolean) {
        unlocked.value = true
        wrongAttemptsLeft.value = null
        viewModelScope.launch {
            container.appLock.enable(pin, biometricEnabled = useBiometric && container.isBiometricAvailable())
        }
    }

    fun disableAppLock() {
        unlocked.value = true
        wrongAttemptsLeft.value = null
        viewModelScope.launch { container.appLock.disable() }
    }

    fun changeAppLockPin(pin: String) {
        unlocked.value = true
        wrongAttemptsLeft.value = null
        viewModelScope.launch { container.appLock.changePin(pin) }
    }

    fun setBiometricUnlock(enabled: Boolean) {
        viewModelScope.launch { container.appLock.setBiometricEnabled(enabled) }
    }

    companion object {
        const val RECENT_LIMIT = 3

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { CallerViewModel(container) }
        }
    }
}
