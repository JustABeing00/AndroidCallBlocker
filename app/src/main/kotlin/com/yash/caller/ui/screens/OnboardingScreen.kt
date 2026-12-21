package com.yash.caller.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yash.caller.R
import com.yash.caller.ui.CallerUiState
import com.yash.caller.ui.CallerViewModel
import com.yash.caller.ui.components.CallerCard
import com.yash.caller.ui.components.CallerMark
import com.yash.caller.ui.components.PrimaryButton
import com.yash.caller.ui.components.roleRequestIntent
import com.yash.caller.ui.theme.CallerColors

/**
 * First-launch screen. Explains the requirements up front, then asks for them one at a time
 * through the real Android system flows: contacts, call-log cleanup, then the call-screening
 * role. Protection is only activated once the role is actually held.
 */
@Composable
fun OnboardingScreen(ui: CallerUiState, viewModel: CallerViewModel) {
    val context = LocalContext.current
    var askedContacts by rememberSaveable { mutableStateOf(false) }
    var askedCallLog by rememberSaveable { mutableStateOf(false) }
    var roleDeclined by rememberSaveable { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshSystemStatus()
        if (viewModel.currentRoleHeld()) {
            roleDeclined = false
            viewModel.onRoleDialogClosed()
        } else {
            roleDeclined = true
        }
    }

    val launchRoleDialog: () -> Unit = {
        val intent = roleRequestIntent(context)
        if (intent != null) {
            roleLauncher.launch(intent)
        } else {
            roleDeclined = true
        }
    }

    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onCallLogPermissionResult(granted)
        // Call-log access is optional: without it calls are still blocked, but Android's
        // "blocked call" rows stay in the dialer.
        if (viewModel.currentRoleHeld()) viewModel.onRoleDialogClosed() else launchRoleDialog()
    }

    val launchCallLogRequest: () -> Unit = {
        askedCallLog = true
        callLogLauncher.launch(Manifest.permission.WRITE_CALL_LOG)
    }

    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onContactsPermissionResult(granted)
        // Continue to call-log cleanup and then the screening role, even if contacts were
        // declined: the role is the one requirement without which Caller cannot screen at all.
        if (!askedCallLog) launchCallLogRequest()
        else if (viewModel.currentRoleHeld()) viewModel.onRoleDialogClosed() else launchRoleDialog()
    }

    val onSetUp: () -> Unit = {
        when {
            !ui.contactsGranted && !askedContacts -> {
                askedContacts = true
                contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
            !ui.callLogAccessGranted && !askedCallLog -> launchCallLogRequest()
            !ui.roleHeld -> launchRoleDialog()
            else -> viewModel.onRoleDialogClosed()
        }
    }

    val buttonLabel = when {
        askedContacts && askedCallLog && !ui.roleHeld -> stringResource(R.string.onboarding_enable_screening)
        else -> stringResource(R.string.onboarding_setup)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CallerMark(Modifier.height(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                color = CallerColors.TextPrimary,
            )
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.onboarding_headline),
            fontSize = 36.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1.0).sp,
            color = CallerColors.TextPrimary,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_supporting),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = CallerColors.TextSecondary,
        )

        Spacer(Modifier.height(20.dp))
        CallerCard {
            PermissionRow(
                iconRes = R.drawable.ic_contacts,
                title = stringResource(R.string.onboarding_perm_contacts_title),
                body = stringResource(R.string.onboarding_perm_contacts_body),
                granted = ui.contactsGranted,
                grantedLabel = stringResource(R.string.onboarding_perm_granted),
                pendingLabel = stringResource(R.string.onboarding_perm_not_granted),
            )
            HorizontalDivider(color = CallerColors.Border)
            PermissionRow(
                iconRes = R.drawable.ic_shield,
                title = stringResource(R.string.onboarding_perm_calllog_title),
                body = stringResource(R.string.onboarding_perm_calllog_body),
                granted = ui.callLogAccessGranted,
                grantedLabel = stringResource(R.string.onboarding_perm_granted),
                pendingLabel = stringResource(R.string.onboarding_perm_not_granted),
            )
            HorizontalDivider(color = CallerColors.Border)
            PermissionRow(
                iconRes = R.drawable.ic_phone,
                title = stringResource(R.string.onboarding_perm_screening_title),
                body = stringResource(R.string.onboarding_perm_screening_body),
                granted = ui.roleHeld,
                grantedLabel = stringResource(R.string.onboarding_perm_active),
                pendingLabel = stringResource(R.string.onboarding_perm_not_enabled),
            )
        }

        if (roleDeclined && !ui.roleHeld) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_role_denied),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = CallerColors.TextSecondary,
            )
        }
        if (!ui.roleAvailable) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.onboarding_role_unavailable),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = CallerColors.TextSecondary,
            )
        }

        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            text = buttonLabel,
            onClick = onSetUp,
            enabled = ui.roleAvailable || ui.roleHeld,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.onboarding_privacy_note),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = CallerColors.TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PermissionRow(
    iconRes: Int,
    title: String,
    body: String,
    granted: Boolean,
    grantedLabel: String,
    pendingLabel: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CallerColors.SurfaceElevated)
                .border(1.dp, CallerColors.Border, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = CallerColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = CallerColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (granted) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = CallerColors.Success,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = if (granted) grantedLabel else pendingLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                        color = if (granted) CallerColors.Success else CallerColors.TextMuted,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                fontSize = 13.sp,
                lineHeight = 18.5.sp,
                color = CallerColors.TextSecondary,
            )
        }
    }
}
