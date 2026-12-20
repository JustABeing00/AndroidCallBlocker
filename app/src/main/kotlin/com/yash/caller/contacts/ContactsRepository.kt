package com.yash.caller.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.yash.caller.core.decision.ContactLookup
import com.yash.caller.core.phone.ContactIndex
import com.yash.caller.core.phone.PhoneNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Country used to interpret national-format phone numbers. Read from the SIM, then the
 * network, then the device locale. None of these getters require a runtime permission.
 */
object DeviceRegion {
    fun current(context: Context): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val sim = runCatching { telephony?.simCountryIso }.getOrNull().asRegion()
        val network = runCatching { telephony?.networkCountryIso }.getOrNull().asRegion()
        val locale = Locale.getDefault().country.asRegion()
        return sim ?: network ?: locale
    }

    private fun String?.asRegion(): String? =
        this?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 && it.all(Char::isLetter) }
}

/**
 * Loads every phone number saved in the device's contacts into an in-memory [ContactIndex]
 * and keeps it fresh:
 *  - an initial load at process start,
 *  - a ContentObserver while the process is alive (contacts added/edited/deleted),
 *  - a bounded synchronous refresh on the screening path when the index is stale or missing.
 *
 * Screening never waits longer than the caller-provided timeout; if contact data cannot be
 * trusted within that budget the lookup reports itself unavailable and the engine fails open.
 */
class ContactsRepository(
    private val context: Context,
    normalizer: PhoneNormalizer,
    regionProvider: () -> String?,
) : ContactLookup {

    private val index = ContactIndex(
        normalizer = normalizer,
        regionProvider = regionProvider,
        clock = { SystemClock.elapsedRealtime() },
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshAsync()
        }
    }

    fun start() {
        runCatching {
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                observer,
            )
        }
        refreshAsync()
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** Drops cached contact data when the permission is no longer held. */
    fun syncPermissionState() {
        if (!hasPermission()) index.clear()
    }

    fun refreshAsync() {
        scope.launch {
            runCatching { refreshMutex.withLock { refreshBlocking() } }
        }
    }

    override fun isSaved(rawNumber: String): Boolean = index.isSaved(rawNumber)

    /**
     * Returns true only when contact permission is held and a fresh, complete contact index
     * is loaded. Refreshes inline (bounded by [timeoutMillis]) when missing or stale.
     * Safe to call from the screening service's main thread.
     */
    fun ensureUsableForScreening(timeoutMillis: Long): Boolean {
        if (!hasPermission()) {
            index.clear()
            return false
        }
        if (index.isFresh(FRESH_FOR_SCREENING_MS)) return true
        val refreshed = runBlocking {
            withTimeoutOrNull(timeoutMillis) {
                refreshMutex.withLock {
                    if (index.isFresh(FRESH_FOR_SCREENING_MS)) {
                        true
                    } else {
                        refreshBlocking()
                    }
                }
            }
        } ?: false
        return refreshed && index.isLoaded()
    }

    /** Performs one full contact query. Returns true when the index was replaced. */
    private fun refreshBlocking(): Boolean {
        if (!hasPermission()) {
            index.clear()
            return false
        }
        val numbers = ArrayList<String>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null,
            )?.use { cursor ->
                val column = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val value = cursor.getString(column)
                    if (!value.isNullOrBlank()) numbers.add(value)
                }
            } ?: return false
        } catch (_: SecurityException) {
            index.clear()
            return false
        } catch (_: Exception) {
            return false
        }
        index.replaceAll(numbers, SystemClock.elapsedRealtime())
        return true
    }

    private companion object {
        /** Contact changes are also pushed by the ContentObserver; this bounds worst-case staleness. */
        const val FRESH_FOR_SCREENING_MS = 30_000L
    }
}
