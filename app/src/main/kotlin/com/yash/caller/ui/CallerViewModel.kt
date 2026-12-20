package com.yash.caller.ui

import android.app.role.RoleManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yash.caller.core.model.BlockedCall
import com.yash.caller.core.model.ProtectionSettings
import com.yash.caller.core.model.ProtectionStatus
import com.yash.caller.core.model.protectionStatusOf
import com.yash.caller.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the UI renders. `protectionStatus` is derived, never guessed. */
data class CallerUiState(
    val loaded: Boolean = false,
    val settings: ProtectionSettings = ProtectionSettings(),
    val roleHeld: Boolean = false,
    val roleAvailable: Boolean = true,
    val contactsGranted: Boolean = false,
    val recentBlocked: List<BlockedCall> = emptyList(),
    val blockedCalls: List<BlockedCall> = emptyList(),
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
)

class CallerViewModel(private val container: AppContainer) : ViewModel() {

    private val systemStatus = MutableStateFlow(readSystemStatus())

    val uiState: StateFlow<CallerUiState> = combine(
        container.settingsRepository.settings,
        systemStatus,
        container.blockedCalls.observeRecent(RECENT_LIMIT),
        container.blockedCalls.observeAll(),
    ) { settings, system, recent, all ->
        CallerUiState(
            loaded = true,
            settings = settings,
            roleHeld = system.roleHeld,
            roleAvailable = system.roleAvailable,
            contactsGranted = system.contactsGranted,
            recentBlocked = recent,
            blockedCalls = all,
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
        )
    }

    /** Re-reads the screening role and contact permission. Call on every ON_RESUME and after system dialogs. */
    fun refreshSystemStatus() {
        systemStatus.value = readSystemStatus()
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

    companion object {
        const val RECENT_LIMIT = 3

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { CallerViewModel(container) }
        }
    }
}
