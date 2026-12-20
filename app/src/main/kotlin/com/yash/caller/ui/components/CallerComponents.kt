package com.yash.caller.ui.components

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yash.caller.R
import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.BlockedCall
import com.yash.caller.ui.theme.CallerColors
import java.util.Locale

/** Builds the system intent that asks the user to make Caller the call-screening app. */
fun roleRequestIntent(context: Context): Intent? {
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
    if (!roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return null
    return roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
}

val CardShape = RoundedCornerShape(16.dp)

@Composable
fun CallerMark(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = painterResource(R.drawable.ic_caller_mark),
        contentDescription = stringResource(R.string.cd_caller_logo),
        modifier = modifier,
    )
}

/** Small uppercase section header, Linear-style. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        modifier = modifier,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.3.sp,
        color = CallerColors.TextMuted,
    )
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, sizeDp: Int = 8) {
    Box(
        modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/** Monochrome switch: white track + dark thumb when on, quiet dark track when off. */
@Composable
fun CallerSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = CallerColors.OnLight,
            checkedTrackColor = CallerColors.TextPrimary,
            checkedBorderColor = CallerColors.TextPrimary,
            uncheckedThumbColor = CallerColors.TextSecondary,
            uncheckedTrackColor = CallerColors.SurfaceElevated,
            uncheckedBorderColor = CallerColors.BorderStrong,
            disabledCheckedThumbColor = CallerColors.OnLight.copy(alpha = 0.5f),
            disabledCheckedTrackColor = CallerColors.TextPrimary.copy(alpha = 0.35f),
            disabledCheckedBorderColor = CallerColors.TextPrimary.copy(alpha = 0.35f),
            disabledUncheckedThumbColor = CallerColors.TextMuted,
            disabledUncheckedTrackColor = CallerColors.Surface,
            disabledUncheckedBorderColor = CallerColors.Border,
        ),
    )
}

/** One protection-rule row: title + description on the left, switch on the right. */
@Composable
fun RuleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 15.dp, bottom = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.55f),
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CallerColors.TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(description, fontSize = 13.sp, lineHeight = 18.sp, color = CallerColors.TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        CallerSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Bordered surface card used for grouped rows. */
@Composable
fun CallerCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(CallerColors.Surface)
            .border(1.dp, CallerColors.Border, CardShape),
        content = content,
    )
}

/** Quiet secondary action button (bordered pill). */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(CallerColors.SurfaceElevated)
            .border(1.dp, CallerColors.BorderStrong, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = CallerColors.TextPrimary)
    }
}

/** Primary action: white pill with dark ink. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .background(if (enabled) CallerColors.TextPrimary else CallerColors.BorderStrong)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) CallerColors.OnLight else CallerColors.TextSecondary,
        )
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_left),
                contentDescription = stringResource(R.string.cd_back),
                tint = CallerColors.TextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = CallerColors.TextPrimary)
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = CallerColors.TextPrimary,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = CallerColors.TextSecondary,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
    }
}

/** Status pill: dot + word, restrained color. */
@Composable
fun StatusBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(CallerColors.BackgroundSecondary)
            .border(1.dp, CallerColors.Border, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CallerColors.TextSecondary)
    }
}

/** Reason label used on blocked-call rows. */
@Composable
fun ReasonChip(reason: BlockReason, modifier: Modifier = Modifier) {
    val labelRes: Int
    val dot: Color
    when (reason) {
        BlockReason.NOT_IN_CONTACTS -> {
            labelRes = R.string.reason_not_in_contacts
            dot = CallerColors.TextMuted
        }
        BlockReason.PRIVATE_NUMBER -> {
            labelRes = R.string.reason_private_number
            dot = CallerColors.BrandRed
        }
        BlockReason.SUSPECTED_SPAM -> {
            labelRes = R.string.reason_suspected_spam
            dot = CallerColors.Warning
        }
    }
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = modifier
            .testTag("reason_chip")
            .clip(shape)
            .background(CallerColors.BackgroundSecondary)
            .border(1.dp, CallerColors.Border, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(labelRes),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            color = CallerColors.TextSecondary,
        )
    }
}

/** A blocked call: number (or "Private caller"), reason chip and a timestamp. */
@Composable
fun BlockedCallRow(
    call: BlockedCall,
    timeText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = call.number ?: stringResource(R.string.label_private_caller),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = CallerColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(7.dp))
            ReasonChip(call.reason)
        }
        Spacer(Modifier.width(12.dp))
        Text(timeText, fontSize = 12.sp, color = CallerColors.TextMuted)
    }
}
