package com.yash.caller.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.yash.caller.ui.screens.LockScreen
import com.yash.caller.ui.screens.PinSetupContent
import com.yash.caller.ui.screens.PinSetupMode
import com.yash.caller.ui.theme.CallerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** On-device Compose UI tests for the app lock (run with `connectedDebugAndroidTest`). */
class LockScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun lockState(
        pinLength: Int = 4,
        verifying: Boolean = false,
        biometricEnabled: Boolean = false,
        biometricAvailable: Boolean = false,
        cooldownUntilMs: Long = 0L,
        wrongAttemptsLeft: Int? = null,
        failures: Int = 0,
    ) = LockUiState(
        enabled = true,
        locked = true,
        pinLength = pinLength,
        biometricEnabled = biometricEnabled,
        biometricAvailable = biometricAvailable,
        cooldownUntilMs = cooldownUntilMs,
        verifying = verifying,
        wrongAttemptsLeft = wrongAttemptsLeft,
        failures = failures,
    )

    private fun typePin(pin: String) {
        for (digit in pin) composeRule.onNodeWithTag("pin_key_$digit").performClick()
    }

    @Test
    fun enteringFullPin_submitsOnce() {
        val submitted = mutableListOf<String>()
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(), onSubmitPin = { submitted += it }, onBiometricClick = {})
            }
        }
        composeRule.onNodeWithText("Caller is locked").assertIsDisplayed()
        composeRule.onNodeWithText("Enter your PIN to continue.").assertIsDisplayed()
        typePin("1234")
        typePin("5678") // keypad is full/locked until verification finishes: must be ignored
        assertEquals(listOf("1234"), submitted)
    }

    @Test
    fun backspace_removesLastDigit() {
        val submitted = mutableListOf<String>()
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(), onSubmitPin = { submitted += it }, onBiometricClick = {})
            }
        }
        typePin("123")
        composeRule.onNodeWithTag("pin_key_backspace").performClick()
        typePin("45")
        assertEquals(listOf("1245"), submitted)
    }

    @Test
    fun verifying_showsProgressAndDisablesKeypad() {
        val submitted = mutableListOf<String>()
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(verifying = true), onSubmitPin = { submitted += it }, onBiometricClick = {})
            }
        }
        composeRule.onNodeWithText("Checking…").assertIsDisplayed()
        typePin("1234")
        assertEquals(emptyList<String>(), submitted)
    }

    @Test
    fun cooldown_showsCountdownAndBlocksInput() {
        val submitted = mutableListOf<String>()
        composeRule.setContent {
            CallerTheme {
                LockScreen(
                    state = lockState(cooldownUntilMs = System.currentTimeMillis() + 25_000L),
                    onSubmitPin = { submitted += it },
                    onBiometricClick = {},
                )
            }
        }
        composeRule.onNodeWithText("Too many attempts", substring = true).assertIsDisplayed()
        typePin("1234")
        assertEquals(emptyList<String>(), submitted)
    }

    @Test
    fun wrongAttempts_showsRemainingTries() {
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(wrongAttemptsLeft = 3), onSubmitPin = {}, onBiometricClick = {})
            }
        }
        composeRule.onNodeWithText("Wrong PIN. 3 attempts left.").assertIsDisplayed()
    }

    @Test
    fun wrongAttempts_lastTryIsSingular() {
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(wrongAttemptsLeft = 1), onSubmitPin = {}, onBiometricClick = {})
            }
        }
        composeRule.onNodeWithText("Wrong PIN. 1 attempt left.").assertIsDisplayed()
    }

    @Test
    fun biometricKey_isHiddenWhenUnavailable() {
        composeRule.setContent {
            CallerTheme {
                LockScreen(state = lockState(biometricEnabled = false), onSubmitPin = {}, onBiometricClick = {})
            }
        }
        composeRule.onNodeWithTag("pin_key_biometric").assertDoesNotExist()
    }

    @Test
    fun biometricKey_isShownAndClickableWhenEnabledAndAvailable() {
        var clicks = 0
        composeRule.setContent {
            CallerTheme {
                LockScreen(
                    state = lockState(biometricEnabled = true, biometricAvailable = true),
                    onSubmitPin = {},
                    onBiometricClick = { clicks++ },
                )
            }
        }
        composeRule.onNodeWithTag("pin_key_biometric").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun pinSetup_mismatchResets_thenMatchingPinsConfirm() {
        var confirmed: String? = null
        composeRule.setContent {
            CallerTheme {
                PinSetupContent(mode = PinSetupMode.SETUP, onDismiss = {}, onConfirm = { confirmed = it })
            }
        }
        composeRule.onNodeWithText("Set app PIN").assertIsDisplayed()
        typePin("1234")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Enter the same PIN again to confirm.").assertIsDisplayed()

        typePin("1235")
        composeRule.onNodeWithText("Save PIN").performClick()
        composeRule.onNodeWithText("PINs do not match. Try again.").assertIsDisplayed()
        assertNull(confirmed)

        typePin("4321")
        composeRule.onNodeWithText("Continue").performClick()
        typePin("4321")
        composeRule.onNodeWithText("Save PIN").performClick()
        assertEquals("4321", confirmed)
    }
}
