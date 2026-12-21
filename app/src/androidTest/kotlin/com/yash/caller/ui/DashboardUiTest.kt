package com.yash.caller.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.BlockedCall
import com.yash.caller.core.model.ProtectionSettings
import com.yash.caller.ui.screens.DashboardContent
import com.yash.caller.ui.theme.CallerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** On-device Compose UI tests for the dashboard (run with `connectedDebugAndroidTest`). */
class DashboardUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun state(
        roleHeld: Boolean = true,
        contactsGranted: Boolean = true,
        callLogAccessGranted: Boolean = true,
        recent: List<BlockedCall> = emptyList(),
    ) = CallerUiState(
        loaded = true,
        settings = ProtectionSettings(activated = true),
        roleHeld = roleHeld,
        roleAvailable = true,
        contactsGranted = contactsGranted,
        callLogAccessGranted = callLogAccessGranted,
        recentBlocked = recent,
        blockedCalls = recent,
    )

    @Test
    fun activeDashboard_showsStatusRulesAndEmptyActivity() {
        var enableCalls = 0
        var allowContacts = 0
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = {},
                    onTogglePrivate = {},
                    onToggleSpam = {},
                    onAllowContacts = { allowContacts++ },
                    onEnableScreening = { enableCalls++ },
                )
            }
        }
        composeRule.onNodeWithText("Active").assertIsDisplayed()
        composeRule.onNodeWithText("Your incoming calls are being screened.").assertIsDisplayed()
        composeRule.onAllNodes(isToggleable()).assertCountEquals(3)
        composeRule.onAllNodes(isToggleable())[0].assertIsOn()
        composeRule.onAllNodes(isToggleable())[1].assertIsOn()
        composeRule.onAllNodes(isToggleable())[2].assertIsOn()
        composeRule.onNodeWithText("All quiet.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Blocked calls will appear here.").performScrollTo().assertIsDisplayed()
        assertEquals(0, enableCalls)
        assertEquals(0, allowContacts)
    }

    @Test
    fun switchingRules_invokesCallbacksWithNewValues() {
        val toggles = mutableListOf<String>()
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = { toggles += "unknown:$it" },
                    onTogglePrivate = { toggles += "private:$it" },
                    onToggleSpam = { toggles += "spam:$it" },
                    onAllowContacts = {},
                    onEnableScreening = {},
                )
            }
        }
        composeRule.onAllNodes(isToggleable())[0].performScrollTo().performClick()
        composeRule.onAllNodes(isToggleable())[1].performScrollTo().performClick()
        composeRule.onAllNodes(isToggleable())[2].performScrollTo().performClick()
        assertEquals(listOf("unknown:false", "private:false", "spam:false"), toggles)
    }

    @Test
    fun missingRole_showsInactiveWithWorkingFixAction() {
        var enableCalls = 0
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(roleHeld = false, contactsGranted = true),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = {},
                    onTogglePrivate = {},
                    onToggleSpam = {},
                    onAllowContacts = {},
                    onEnableScreening = { enableCalls++ },
                )
            }
        }
        composeRule.onNodeWithText("Inactive").assertIsDisplayed()
        composeRule.onNodeWithText("Call screening is off").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on call screening").performScrollTo().performClick()
        assertEquals(1, enableCalls)
    }

    @Test
    fun missingContacts_showsLimitedWithWorkingFixAction() {
        var allowContacts = 0
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(roleHeld = true, contactsGranted = false),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = {},
                    onTogglePrivate = {},
                    onToggleSpam = {},
                    onAllowContacts = { allowContacts++ },
                    onEnableScreening = {},
                )
            }
        }
        composeRule.onNodeWithText("Limited").assertIsDisplayed()
        composeRule.onNodeWithText("Contact access needed").assertIsDisplayed()
        composeRule.onNodeWithText("Allow contact access").performScrollTo().performClick()
        assertEquals(1, allowContacts)
    }

    @Test
    fun missingCallLogAccess_showsDialerCleanupFixWithWorkingAction() {
        var allowCallLog = 0
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(roleHeld = true, contactsGranted = true, callLogAccessGranted = false),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = {},
                    onTogglePrivate = {},
                    onToggleSpam = {},
                    onAllowContacts = {},
                    onEnableScreening = {},
                    onAllowCallLog = { allowCallLog++ },
                )
            }
        }
        // Calls are still screened: protection itself is Active, only dialer cleanup is missing.
        composeRule.onNodeWithText("Active").assertIsDisplayed()
        composeRule.onNodeWithText("Blocked calls still show in your dialer").assertIsDisplayed()
        composeRule.onNodeWithText("Allow call-log access").performScrollTo().performClick()
        assertEquals(1, allowCallLog)
    }

    @Test
    fun recentBlockedCalls_areListedWithReasons() {
        val now = System.currentTimeMillis()
        val recent = listOf(
            BlockedCall(1, now, "+1 415 555 0199", BlockReason.NOT_IN_CONTACTS),
            BlockedCall(2, now - 60_000, null, BlockReason.PRIVATE_NUMBER),
            BlockedCall(3, now - 120_000, "9123456780", BlockReason.SUSPECTED_SPAM),
        )
        composeRule.setContent {
            CallerTheme {
                DashboardContent(
                    ui = state(recent = recent),
                    onOpenSettings = {},
                    onOpenActivity = {},
                    onToggleUnknown = {},
                    onTogglePrivate = {},
                    onToggleSpam = {},
                    onAllowContacts = {},
                    onEnableScreening = {},
                )
            }
        }
        composeRule.onNodeWithText("+1 415 555 0199").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Private caller").performScrollTo().assertIsDisplayed()
        // Three recent rows, each with its own reason chip, newest first.
        composeRule.onAllNodesWithTag("reason_chip").assertCountEquals(3)
        composeRule.onAllNodesWithText("Not in contacts").assertCountEquals(1)
        composeRule.onAllNodesWithText("Suspected spam").fetchSemanticsNodes().let {
            // One in "Recent activity" (the chip), one as the rule title.
            assertEquals(2, it.size)
        }
    }
}
