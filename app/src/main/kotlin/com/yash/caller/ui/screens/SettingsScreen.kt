package com.yash.caller.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yash.caller.BuildConfig
import com.yash.caller.R
import com.yash.caller.core.model.ProtectionStatus
import com.yash.caller.ui.CallerUiState
import com.yash.caller.ui.CallerViewModel
import com.yash.caller.ui.components.CallerCard
import com.yash.caller.ui.components.CallerMark
import com.yash.caller.ui.components.PillButton
import com.yash.caller.ui.components.RuleRow
import com.yash.caller.ui.components.SectionLabel
import com.yash.caller.ui.components.StatusBadge
import com.yash.caller.ui.components.TopBar
import com.yash.caller.ui.components.roleRequestIntent
import com.yash.caller.ui.theme.CallerColors

@Composable
fun SettingsScreen(ui: CallerUiState, viewModel: CallerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var pinDialogMode by rememberSaveable { mutableStateOf<PinSetupMode?>(null) }

    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onContactsPermissionResult(granted)
    }
    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onCallLogPermissionResult(granted)
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onRoleDialogClosed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        TopBar(
            title = stringResource(R.string.settings_title),
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            // Protection status
            ProtectionStatusCard(ui)

            // Blocking rules
            Spacer(Modifier.height(30.dp))
            SectionLabel(stringResource(R.string.settings_section_rules))
            Spacer(Modifier.height(12.dp))
            CallerCard {
                RuleRow(
                    title = stringResource(R.string.rule_unknown_title),
                    description = stringResource(R.string.rule_unknown_desc),
                    checked = ui.settings.blockUnknown,
                    onCheckedChange = viewModel::setBlockUnknown,
                )
                HorizontalDivider(color = CallerColors.Border)
                RuleRow(
                    title = stringResource(R.string.rule_private_title),
                    description = stringResource(R.string.rule_private_desc),
                    checked = ui.settings.blockPrivate,
                    onCheckedChange = viewModel::setBlockPrivate,
                )
                HorizontalDivider(color = CallerColors.Border)
                RuleRow(
                    title = stringResource(R.string.rule_spam_title),
                    description = stringResource(R.string.rule_spam_desc),
                    checked = ui.settings.blockSpam,
                    onCheckedChange = viewModel::setBlockSpam,
                )
            }

            // Security — optional app lock protecting all blocked-call history
            Spacer(Modifier.height(30.dp))
            SectionLabel(stringResource(R.string.settings_section_security))
            Spacer(Modifier.height(12.dp))
            CallerCard {
                RuleRow(
                    title = stringResource(R.string.settings_app_lock),
                    description = stringResource(R.string.settings_app_lock_desc),
                    checked = ui.lock.enabled,
                    onCheckedChange = { checked ->
                        if (checked) pinDialogMode = PinSetupMode.SETUP else viewModel.disableAppLock()
                    },
                )
                if (ui.lock.enabled) {
                    HorizontalDivider(color = CallerColors.Border)
                    RuleRow(
                        title = stringResource(R.string.settings_biometric_unlock),
                        description = if (ui.lock.biometricAvailable) {
                            stringResource(R.string.settings_biometric_unlock_desc)
                        } else {
                            stringResource(R.string.settings_biometric_unavailable)
                        },
                        checked = ui.lock.biometricEnabled && ui.lock.biometricAvailable,
                        onCheckedChange = viewModel::setBiometricUnlock,
                        enabled = ui.lock.biometricAvailable,
                    )
                    HorizontalDivider(color = CallerColors.Border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { pinDialogMode = PinSetupMode.CHANGE }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_change_pin),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = CallerColors.TextPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.settings_change_pin_desc),
                                fontSize = 13.sp,
                                color = CallerColors.TextSecondary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = CallerColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // System access
            Spacer(Modifier.height(30.dp))
            SectionLabel(stringResource(R.string.settings_section_access))
            Spacer(Modifier.height(12.dp))
            CallerCard {
                AccessRow(
                    title = stringResource(R.string.settings_contacts),
                    status = stringResource(if (ui.contactsGranted) R.string.settings_granted else R.string.settings_not_granted),
                    ok = ui.contactsGranted,
                    actionLabel = if (!ui.contactsGranted) stringResource(R.string.settings_action_allow) else null,
                    onAction = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
                )
                HorizontalDivider(color = CallerColors.Border)
                AccessRow(
                    title = stringResource(R.string.settings_screening),
                    status = stringResource(if (ui.roleHeld) R.string.settings_active else R.string.settings_not_active),
                    ok = ui.roleHeld,
                    actionLabel = if (!ui.roleHeld && ui.roleAvailable) stringResource(R.string.settings_action_enable) else null,
                    onAction = { roleRequestIntent(context)?.let(roleLauncher::launch) },
                )
                HorizontalDivider(color = CallerColors.Border)
                AccessRow(
                    title = stringResource(R.string.settings_calllog_title),
                    status = stringResource(
                        if (ui.callLogAccessGranted) R.string.settings_calllog_granted
                        else R.string.settings_calllog_not_granted,
                    ),
                    ok = ui.callLogAccessGranted,
                    actionLabel = if (!ui.callLogAccessGranted) stringResource(R.string.settings_action_allow) else null,
                    onAction = { callLogLauncher.launch(Manifest.permission.WRITE_CALL_LOG) },
                )
            }

            // Privacy
            Spacer(Modifier.height(30.dp))
            SectionLabel(stringResource(R.string.settings_section_privacy))
            Spacer(Modifier.height(12.dp))
            CallerCard {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_privacy_body),
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = CallerColors.TextSecondary,
                    )
                    if (ui.blockedCalls.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.settings_clear_history),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { showClearDialog = true }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = CallerColors.Danger,
                        )
                    }
                }
            }

            // About
            Spacer(Modifier.height(30.dp))
            SectionLabel(stringResource(R.string.settings_section_about))
            Spacer(Modifier.height(12.dp))
            CallerCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_version),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = CallerColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(BuildConfig.VERSION_NAME, fontSize = 14.sp, color = CallerColors.TextSecondary)
                }
            }

            Spacer(Modifier.height(36.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CallerMark(Modifier.height(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.tagline), fontSize = 12.sp, color = CallerColors.TextMuted)
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    pinDialogMode?.let { mode ->
        PinSetupDialog(
            mode = mode,
            onDismiss = { pinDialogMode = null },
            onConfirm = { pin ->
                when (mode) {
                    PinSetupMode.SETUP -> viewModel.enableAppLock(pin, useBiometric = ui.lock.biometricAvailable)
                    PinSetupMode.CHANGE -> viewModel.changeAppLockPin(pin)
                }
                pinDialogMode = null
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CallerColors.SurfaceElevated,
            titleContentColor = CallerColors.TextPrimary,
            textContentColor = CallerColors.TextSecondary,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = stringResource(R.string.settings_clear_dialog_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_clear_dialog_body),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearHistory(); showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.settings_clear_confirm),
                        color = CallerColors.Danger,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.settings_cancel),
                        color = CallerColors.TextSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
        )
    }
}

@Composable
private fun ProtectionStatusCard(ui: CallerUiState) {
    val status = ui.protectionStatus
    val wordRes: Int
    val detailRes: Int
    val color: Color
    when (status) {
        ProtectionStatus.ACTIVE -> {
            wordRes = R.string.status_active
            detailRes = R.string.settings_protection_detail_active
            color = CallerColors.Success
        }
        ProtectionStatus.LIMITED -> {
            wordRes = R.string.status_limited
            detailRes = R.string.settings_protection_detail_limited
            color = CallerColors.Warning
        }
        ProtectionStatus.INACTIVE -> {
            wordRes = R.string.status_inactive
            detailRes = R.string.settings_protection_detail_inactive
            color = CallerColors.Danger
        }
    }
    CallerCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_protection),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = CallerColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(detailRes),
                    fontSize = 13.sp,
                    color = CallerColors.TextSecondary,
                )
            }
            Spacer(Modifier.width(12.dp))
            StatusBadge(text = stringResource(wordRes), color = color)
        }
    }
}

@Composable
private fun AccessRow(
    title: String,
    status: String,
    ok: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CallerColors.TextPrimary)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ok) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = CallerColors.Success,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(status, fontSize = 13.sp, color = CallerColors.TextSecondary)
            }
        }
        if (actionLabel != null) {
            Spacer(Modifier.width(12.dp))
            PillButton(text = actionLabel, onClick = onAction)
        }
    }
}
