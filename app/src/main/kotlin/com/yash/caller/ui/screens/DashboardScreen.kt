package com.yash.caller.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.yash.caller.R
import com.yash.caller.core.model.ProtectionStatus
import com.yash.caller.ui.CallerUiState
import com.yash.caller.ui.CallerViewModel
import com.yash.caller.ui.components.BlockedCallRow
import com.yash.caller.ui.components.CallerCard
import com.yash.caller.ui.components.CallerMark
import com.yash.caller.ui.components.EmptyState
import com.yash.caller.ui.components.PillButton
import com.yash.caller.ui.components.RuleRow
import com.yash.caller.ui.components.SectionLabel
import com.yash.caller.ui.components.StatusDot
import com.yash.caller.ui.format.formatCompactTimestamp
import com.yash.caller.ui.components.roleRequestIntent
import com.yash.caller.ui.theme.CallerColors
import java.util.Locale

@Composable
fun DashboardScreen(
    ui: CallerUiState,
    viewModel: CallerViewModel,
    onOpenSettings: () -> Unit,
    onOpenActivity: () -> Unit,
) {
    val context = LocalContext.current
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onContactsPermissionResult(granted)
    }
    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onCallLogPermissionResult(granted)
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onRoleDialogClosed()
    }
    DashboardContent(
        ui = ui,
        onOpenSettings = onOpenSettings,
        onOpenActivity = onOpenActivity,
        onToggleUnknown = viewModel::setBlockUnknown,
        onTogglePrivate = viewModel::setBlockPrivate,
        onToggleSpam = viewModel::setBlockSpam,
        onAllowContacts = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
        onEnableScreening = { roleRequestIntent(context)?.let(roleLauncher::launch) },
        onAllowCallLog = { callLogLauncher.launch(Manifest.permission.WRITE_CALL_LOG) },
    )
}

/** Stateless dashboard: renders exactly what [ui] says, with no access to Android APIs. */
@Composable
fun DashboardContent(
    ui: CallerUiState,
    onOpenSettings: () -> Unit,
    onOpenActivity: () -> Unit,
    onToggleUnknown: (Boolean) -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onToggleSpam: (Boolean) -> Unit,
    onAllowContacts: () -> Unit,
    onEnableScreening: () -> Unit,
    onAllowCallLog: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val status = ui.protectionStatus
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // Header: brand on the left, settings on the right.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CallerMark(Modifier.height(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                color = CallerColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = CallerColors.TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.height(40.dp))

        // Protection status — the visual centrepiece.
        Text(
            text = stringResource(R.string.dashboard_protection_label).uppercase(Locale.getDefault()),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.4.sp,
            color = CallerColors.TextMuted,
        )
        Spacer(Modifier.height(12.dp))
        Crossfade(
            targetState = status,
            modifier = Modifier.fillMaxWidth(),
            animationSpec = tween(260),
            label = "protectionStatus",
        ) { current ->
            StatusSummary(current)
        }

        // Fix-it card appears when something real is missing: role, contacts, or call-log
        // access (without it Android's "blocked call" entries stay in the dialer).
        AnimatedVisibility(
            visible = status != ProtectionStatus.ACTIVE || !ui.callLogAccessGranted,
            enter = fadeIn(tween(220)) + expandVertically(tween(260)),
            exit = fadeOut(tween(160)) + shrinkVertically(tween(220)),
        ) {
            Column {
                Spacer(Modifier.height(22.dp))
                CallerCard {
                    if (!ui.roleHeld) {
                        FixSection(
                            title = stringResource(R.string.fix_screening_title),
                            body = stringResource(R.string.fix_screening_body),
                            actionLabel = stringResource(R.string.fix_screening_action),
                            onAction = onEnableScreening,
                        )
                    }
                    if (!ui.roleHeld && !ui.contactsGranted) HorizontalDivider(color = CallerColors.Border)
                    if (!ui.contactsGranted) {
                        FixSection(
                            title = stringResource(R.string.fix_contacts_title),
                            body = stringResource(R.string.fix_contacts_body),
                            actionLabel = stringResource(R.string.fix_contacts_action),
                            onAction = onAllowContacts,
                        )
                    }
                    if ((!ui.roleHeld || !ui.contactsGranted) && !ui.callLogAccessGranted) {
                        HorizontalDivider(color = CallerColors.Border)
                    }
                    if (!ui.callLogAccessGranted) {
                        FixSection(
                            title = stringResource(R.string.fix_calllog_title),
                            body = stringResource(R.string.fix_calllog_body),
                            actionLabel = stringResource(R.string.fix_calllog_action),
                            onAction = onAllowCallLog,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(40.dp))

        // Protection rules.
        SectionLabel(stringResource(R.string.section_rules))
        Spacer(Modifier.height(12.dp))
        CallerCard {
            RuleRow(
                title = stringResource(R.string.rule_unknown_title),
                description = stringResource(R.string.rule_unknown_desc),
                checked = ui.settings.blockUnknown,
                onCheckedChange = onToggleUnknown,
            )
            HorizontalDivider(color = CallerColors.Border)
            RuleRow(
                title = stringResource(R.string.rule_private_title),
                description = stringResource(R.string.rule_private_desc),
                checked = ui.settings.blockPrivate,
                onCheckedChange = onTogglePrivate,
            )
            HorizontalDivider(color = CallerColors.Border)
            RuleRow(
                title = stringResource(R.string.rule_spam_title),
                description = stringResource(R.string.rule_spam_desc),
                checked = ui.settings.blockSpam,
                onCheckedChange = onToggleSpam,
            )
        }

        Spacer(Modifier.height(40.dp))

        // Recent activity.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.section_recent), Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenActivity)
                    .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.see_all),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = CallerColors.TextSecondary,
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = CallerColors.TextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val recent = ui.recentBlocked
        if (recent.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.empty_title),
                body = stringResource(R.string.empty_body),
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            )
        } else {
            Column {
                recent.forEachIndexed { index, call ->
                    BlockedCallRow(call = call, timeText = formatCompactTimestamp(call.timestamp))
                    if (index < recent.lastIndex) HorizontalDivider(color = CallerColors.Border)
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun StatusSummary(status: ProtectionStatus) {
    val wordRes: Int
    val subtitleRes: Int
    val dot: Color
    when (status) {
        ProtectionStatus.ACTIVE -> {
            wordRes = R.string.status_active
            subtitleRes = R.string.dashboard_active_subtitle
            dot = CallerColors.Success
        }
        ProtectionStatus.LIMITED -> {
            wordRes = R.string.status_limited
            subtitleRes = R.string.dashboard_limited_subtitle
            dot = CallerColors.Warning
        }
        ProtectionStatus.INACTIVE -> {
            wordRes = R.string.status_inactive
            subtitleRes = R.string.dashboard_inactive_subtitle
            dot = CallerColors.Danger
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color = dot, sizeDp = 9)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(wordRes),
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.8).sp,
                color = CallerColors.TextPrimary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(subtitleRes),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = CallerColors.TextSecondary,
        )
    }
}

@Composable
private fun FixSection(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(18.dp),
    ) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CallerColors.TextPrimary)
        Spacer(Modifier.height(5.dp))
        Text(body, fontSize = 13.sp, lineHeight = 19.sp, color = CallerColors.TextSecondary)
        Spacer(Modifier.height(14.dp))
        PillButton(text = actionLabel, onClick = onAction)
    }
}
