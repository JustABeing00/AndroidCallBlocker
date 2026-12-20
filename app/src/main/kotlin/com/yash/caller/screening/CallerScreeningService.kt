package com.yash.caller.screening

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.util.Log
import com.yash.caller.CallerApp
import com.yash.caller.core.model.AllowReason
import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.CallDirection
import com.yash.caller.core.model.CallerPresentation
import com.yash.caller.core.model.IncomingCall
import com.yash.caller.core.model.NumberVerification
import com.yash.caller.core.model.ScreeningDecision
import com.yash.caller.di.AppContainer
import kotlinx.coroutines.launch

/**
 * The system-bound call-screening entry point (Android's official CallScreeningService).
 *
 * Android binds this service for new calls when Caller holds the call-screening role.
 * Everything here happens locally and synchronously inside Android's five-second budget:
 * settings snapshot -> contact index check -> pure [com.yash.caller.core.decision.DecisionEngine]
 * -> respondToCall(). The blocked-call record is written asynchronously after responding.
 * Any error, timeout or missing data fails open (the call is allowed), matching Android's
 * own behaviour when a screening service does not answer in time.
 */
class CallerScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val startedAt = SystemClock.elapsedRealtime()
        try {
            val call = callDetails.toIncomingCall()

            // Outgoing calls are never screened or interfered with. The platform ignores
            // respondToCall for them, so there is nothing to answer.
            if (call.direction != CallDirection.INCOMING) return

            val container = (application as CallerApp).container

            val settings = container.settingsRepository.awaitSnapshot(SETTINGS_TIMEOUT_MS)
            if (settings == null) {
                allow(callDetails, AllowReason.FAIL_OPEN, startedAt)
                return
            }
            if (!settings.activated) {
                allow(callDetails, AllowReason.NOT_ACTIVATED, startedAt)
                return
            }

            val needsContacts = settings.blockUnknown || settings.blockSpam
            val contactsAvailable =
                needsContacts && container.contactsRepository.ensureUsableForScreening(CONTACTS_TIMEOUT_MS)

            when (val decision = container.decisionEngine.decide(call, settings, contactsAvailable)) {
                is ScreeningDecision.Allow -> allow(callDetails, decision.reason, startedAt)
                is ScreeningDecision.Block -> block(container, callDetails, call, decision.reason, startedAt)
            }
        } catch (t: Throwable) {
            // Fail open: an unexpected error must never leave the user unable to receive calls.
            Log.w(TAG, "Screening failed; allowing the call", t)
            runCatching { respondToCall(callDetails, ALLOW_RESPONSE) }
        }
    }

    private fun allow(details: Call.Details, reason: AllowReason, startedAt: Long) {
        respondToCall(details, ALLOW_RESPONSE)
        Log.i(TAG, "allowed reason=$reason in ${SystemClock.elapsedRealtime() - startedAt}ms")
    }

    private fun block(
        container: AppContainer,
        details: Call.Details,
        call: IncomingCall,
        reason: BlockReason,
        startedAt: Long,
    ) {
        // Respond first: recording happens on a background coroutine and can never delay
        // or prevent the rejection.
        respondToCall(details, BLOCK_RESPONSE)
        Log.i(TAG, "blocked reason=$reason in ${SystemClock.elapsedRealtime() - startedAt}ms")

        val timestamp = details.creationTimeMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        container.appScope.launch {
            runCatching { container.blockedCalls.record(timestamp, call.number, reason) }
                .onFailure { Log.w(TAG, "Could not record blocked call", it) }
        }
    }

    private fun Call.Details.toIncomingCall(): IncomingCall {
        val direction = when (callDirection) {
            Call.Details.DIRECTION_INCOMING -> CallDirection.INCOMING
            Call.Details.DIRECTION_OUTGOING -> CallDirection.OUTGOING
            else -> CallDirection.UNKNOWN
        }

        val number = handle?.let { uri ->
            if (uri.scheme == null || uri.scheme == PhoneAccount.SCHEME_TEL) {
                uri.schemeSpecificPart?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }

        val presentation = when (handlePresentation) {
            TelecomManager.PRESENTATION_RESTRICTED -> CallerPresentation.RESTRICTED
            TelecomManager.PRESENTATION_UNKNOWN -> CallerPresentation.UNKNOWN
            TelecomManager.PRESENTATION_UNAVAILABLE -> CallerPresentation.UNAVAILABLE
            TelecomManager.PRESENTATION_PAYPHONE -> CallerPresentation.PAYPHONE
            else -> if (number == null) CallerPresentation.UNAVAILABLE else CallerPresentation.ALLOWED
        }

        // getCallerNumberVerificationStatus() was added in Android 11 (API 30).
        val verification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (callerNumberVerificationStatus) {
                Connection.VERIFICATION_STATUS_PASSED -> NumberVerification.PASSED
                Connection.VERIFICATION_STATUS_FAILED -> NumberVerification.FAILED
                else -> NumberVerification.NOT_VERIFIED
            }
        } else {
            NumberVerification.UNSUPPORTED
        }

        val emergency = hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)

        return IncomingCall(
            direction = direction,
            number = number,
            presentation = presentation,
            verification = verification,
            isEmergency = emergency,
        )
    }

    private companion object {
        const val TAG = "CallerScreening"

        /** Worst case 1.5s + 1.5s = 3s, leaving headroom inside Android's 5s deadline. */
        const val SETTINGS_TIMEOUT_MS = 1_500L
        const val CONTACTS_TIMEOUT_MS = 1_500L

        val ALLOW_RESPONSE: CallScreeningService.CallResponse =
            CallScreeningService.CallResponse.Builder().build()

        val BLOCK_RESPONSE: CallScreeningService.CallResponse =
            CallScreeningService.CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                // Leave no trace in the system call log: a blocked caller must not appear in
                // the dialer (not even with a "blocked" badge). Caller keeps its own protected
                // history instead.
                .setSkipCallLog(true)
                // No missed-call notification for a call Caller rejected.
                .setSkipNotification(true)
                .build()
    }
}
