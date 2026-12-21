package com.yash.caller.di

import android.app.Application
import android.app.role.RoleManager
import androidx.biometric.BiometricManager
import com.yash.caller.contacts.ContactsRepository
import com.yash.caller.contacts.DeviceRegion
import com.yash.caller.core.decision.DecisionEngine
import com.yash.caller.core.phone.LibPhoneNumberNormalizer
import com.yash.caller.core.phone.PhoneNormalizer
import com.yash.caller.data.db.BlockedCallRepository
import com.yash.caller.data.db.CallerDatabase
import com.yash.caller.data.prefs.AppLockRepository
import com.yash.caller.data.prefs.SettingsRepository
import com.yash.caller.screening.CallLogCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container. Deliberately tiny so the screening path stays lightweight. */
class AppContainer(private val application: Application) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val normalizer: PhoneNormalizer = LibPhoneNumberNormalizer()

    val contactsRepository = ContactsRepository(
        context = application,
        normalizer = normalizer,
        regionProvider = { DeviceRegion.current(application) },
    )

    val decisionEngine = DecisionEngine(contactsRepository)

    val settingsRepository = SettingsRepository(application)

    val appLock = AppLockRepository(application)

    /** Deletes the BLOCKED_TYPE call-log row Android writes for every call Caller rejects. */
    val callLogCleaner = CallLogCleaner(application)

    /** True when the device has a usable biometric (fingerprint/face) the user has enrolled. */
    fun isBiometricAvailable(): Boolean =
        BiometricManager.from(application)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    val roleManager: RoleManager? = application.getSystemService(RoleManager::class.java)

    private val database = CallerDatabase.get(application)

    val blockedCalls = BlockedCallRepository(database.blockedCallDao())

    init {
        contactsRepository.start()
    }
}
