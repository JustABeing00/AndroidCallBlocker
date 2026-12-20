package com.yash.caller.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yash.caller.R
import com.yash.caller.ui.LockUiState
import com.yash.caller.ui.components.CallerMark
import com.yash.caller.ui.components.PrimaryButton
import com.yash.caller.ui.theme.CallerColors
import kotlinx.coroutines.delay
import java.util.Locale

private val KeySize = 66.dp
private val KeySpacing = 24.dp

/**
 * Full-screen gate shown whenever the app lock is engaged. Stateless: all lock state comes
 * from [LockUiState] and every user action is a callback, so it is directly UI-testable.
 */
@Composable
fun LockScreen(
    state: LockUiState,
    onSubmitPin: (String) -> Unit,
    onBiometricClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val pinLength = state.pinLength.coerceIn(4, 6)
    val nowMs = rememberNowWhileCooling(state.cooldownUntilMs)
    val coolingDown = state.cooldownUntilMs > nowMs
    val busy = state.verifying || coolingDown
    val shake = remember { Animatable(0f) }

    // A wrong PIN clears the entry and shakes the dots.
    LaunchedEffect(state.failures) {
        if (state.failures > 0) {
            input = ""
            shake.shake()
        }
    }
    // A cooldown also clears whatever was typed.
    LaunchedEffect(coolingDown) {
        if (coolingDown) input = ""
    }

    val pressDigit: (Char) -> Unit = { digit ->
        if (!busy && input.length < pinLength) {
            val next = input + digit
            input = next
            if (next.length == pinLength) onSubmitPin(next)
        }
    }
    val pressBackspace: () -> Unit = {
        if (!busy && input.isNotEmpty()) input = input.dropLast(1)
    }

    val subtitle = when {
        coolingDown -> stringResource(R.string.lock_cooldown, formatCountdown(state.cooldownUntilMs - nowMs))
        state.wrongAttemptsLeft != null && state.wrongAttemptsLeft > 0 ->
            pluralStringResource(R.plurals.lock_wrong_pin, state.wrongAttemptsLeft, state.wrongAttemptsLeft)
        state.verifying -> stringResource(R.string.lock_verifying)
        else -> stringResource(R.string.lock_subtitle)
    }
    val subtitleColor = when {
        coolingDown || (state.wrongAttemptsLeft ?: 0) > 0 -> CallerColors.Danger
        state.verifying -> CallerColors.TextSecondary
        else -> CallerColors.TextSecondary
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp)
            .testTag("lock_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        CallerMark(Modifier.height(30.dp))
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.lock_title),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = CallerColors.TextPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            modifier = Modifier.heightIn(min = 42.dp),
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = subtitleColor,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        PinDots(
            length = pinLength,
            filled = input.length,
            modifier = Modifier.graphicsLayer { translationX = shake.value },
        )
        Spacer(Modifier.weight(1f))
        PinKeypad(
            enabled = !busy,
            showBiometric = state.biometricEnabled && state.biometricAvailable,
            biometricEnabled = !state.verifying,
            onDigit = pressDigit,
            onBackspace = pressBackspace,
            onBiometric = onBiometricClick,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.lock_privacy_note),
            fontSize = 12.sp,
            color = CallerColors.TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun rememberNowWhileCooling(cooldownUntilMs: Long): Long {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(cooldownUntilMs) {
        nowMs = System.currentTimeMillis()
        while (nowMs < cooldownUntilMs) {
            delay(250)
            nowMs = System.currentTimeMillis()
        }
    }
    return nowMs
}

private fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = ((remainingMs.coerceAtLeast(0) + 999) / 1000)
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

private suspend fun Animatable<Float, AnimationVector1D>.shake() {
    repeat(3) {
        animateTo(16f, tween(35))
        animateTo(-16f, tween(35))
    }
    animateTo(0f, tween(35))
}

@Composable
fun PinDots(length: Int, filled: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.testTag("pin_dots"),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(length) { index ->
            val on = index < filled
            Box(
                Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .then(
                        if (on) {
                            Modifier.background(CallerColors.TextPrimary)
                        } else {
                            Modifier.border(1.5.dp, CallerColors.BorderStrong, CircleShape)
                        },
                    ),
            )
        }
    }
}

@Composable
fun PinKeypad(
    enabled: Boolean,
    showBiometric: Boolean,
    biometricEnabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(KeySpacing)) {
                for (digit in row) {
                    PinKey(
                        label = digit.toString(),
                        enabled = enabled,
                        onClick = { onDigit(digit) },
                        modifier = Modifier.testTag("pin_key_$digit"),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeySpacing), verticalAlignment = Alignment.CenterVertically) {
            if (showBiometric) {
                PinIconKey(
                    iconRes = R.drawable.ic_fingerprint,
                    contentDescription = stringResource(R.string.cd_unlock_biometric),
                    enabled = biometricEnabled,
                    onClick = onBiometric,
                    tint = CallerColors.TextPrimary,
                    modifier = Modifier.testTag("pin_key_biometric"),
                )
            } else {
                Spacer(Modifier.size(KeySize))
            }
            PinKey(
                label = "0",
                enabled = enabled,
                onClick = { onDigit('0') },
                modifier = Modifier.testTag("pin_key_0"),
            )
            PinIconKey(
                iconRes = R.drawable.ic_backspace,
                contentDescription = stringResource(R.string.cd_backspace),
                enabled = enabled,
                onClick = onBackspace,
                tint = CallerColors.TextSecondary,
                modifier = Modifier.testTag("pin_key_backspace"),
            )
        }
    }
}

@Composable
private fun PinKey(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(KeySize)
            .clip(CircleShape)
            .background(CallerColors.SurfaceElevated)
            .border(1.dp, CallerColors.Border, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) CallerColors.TextPrimary else CallerColors.TextMuted,
        )
    }
}

@Composable
private fun PinIconKey(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(KeySize)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(26.dp),
        )
    }
}

enum class PinSetupMode { SETUP, CHANGE }

/** Full-screen dialog used from Settings to set or change the app PIN. */
@Composable
fun PinSetupDialog(
    mode: PinSetupMode,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        PinSetupContent(mode = mode, onDismiss = onDismiss, onConfirm = onConfirm)
    }
}

/** Two-step PIN entry (choose, then confirm) on the app's dark surface. */
@Composable
fun PinSetupContent(
    mode: PinSetupMode,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    var firstPin by rememberSaveable { mutableStateOf("") }
    var input by rememberSaveable { mutableStateOf("") }
    var mismatch by rememberSaveable { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }

    LaunchedEffect(mismatch) {
        if (mismatch) shake.shake()
    }

    val submitStep: () -> Unit = {
        if (!confirming) {
            firstPin = input
            input = ""
            mismatch = false
            confirming = true
        } else if (input == firstPin) {
            onConfirm(input)
        } else {
            confirming = false
            firstPin = ""
            input = ""
            mismatch = true
        }
    }

    val titleRes = if (mode == PinSetupMode.SETUP) R.string.pin_setup_title else R.string.pin_change_title
    val firstSubtitleRes = if (mode == PinSetupMode.SETUP) R.string.pin_setup_subtitle else R.string.pin_change_subtitle
    val subtitle = when {
        mismatch -> stringResource(R.string.pin_mismatch)
        confirming -> stringResource(R.string.pin_confirm_subtitle)
        else -> stringResource(firstSubtitleRes)
    }
    val maxLength = if (confirming) firstPin.length else 6
    val dotsLength = if (confirming) firstPin.length else input.length.coerceAtLeast(4)
    val canContinue = if (confirming) input.length == firstPin.length else input.length in 4..6

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CallerColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp)
            .testTag("pin_setup"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_left),
                    contentDescription = stringResource(R.string.cd_close),
                    tint = CallerColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(titleRes),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = CallerColors.TextPrimary,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = subtitle,
            modifier = Modifier.heightIn(min = 42.dp),
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = if (mismatch) CallerColors.Danger else CallerColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        PinDots(
            length = dotsLength,
            filled = input.length,
            modifier = Modifier.graphicsLayer { translationX = shake.value },
        )
        Spacer(Modifier.weight(1f))
        PinKeypad(
            enabled = true,
            showBiometric = false,
            biometricEnabled = false,
            onDigit = { digit -> if (input.length < maxLength) input += digit },
            onBackspace = { if (input.isNotEmpty()) input = input.dropLast(1) },
            onBiometric = {},
        )
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = stringResource(if (confirming) R.string.pin_save else R.string.pin_continue),
            onClick = submitStep,
            enabled = canContinue,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.pin_warning),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = CallerColors.TextMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
    }
}
