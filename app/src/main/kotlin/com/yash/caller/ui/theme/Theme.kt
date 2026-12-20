package com.yash.caller.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yash.caller.R

/** Caller's monochrome dark palette. The four brand colors are reserved for the infinity mark / tiny accents. */
object CallerColors {
    val Background = Color(0xFF050505)
    val BackgroundSecondary = Color(0xFF0A0A0A)
    val Surface = Color(0xFF111111)
    val SurfaceElevated = Color(0xFF151515)
    val Border = Color(0xFF242424)
    val BorderStrong = Color(0xFF2E2E2E)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFF929292)
    val TextMuted = Color(0xFF626262)
    val Success = Color(0xFF3FB27F)
    val Danger = Color(0xFFE5484D)
    val Warning = Color(0xFFFBBC05)
    val OnLight = Color(0xFF0A0A0A)

    val BrandBlue = Color(0xFF4285F4)
    val BrandRed = Color(0xFFEA4335)
    val BrandYellow = Color(0xFFFBBC05)
    val BrandGreen = Color(0xFF34A853)
}

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight): Font = Font(
    resId = R.font.inter_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

/** Inter, bundled with the app (SIL Open Font License). Variable font, pinned to the weights we use. */
val InterFamily: FontFamily = FontFamily(
    inter(FontWeight.Normal),
    inter(FontWeight.Medium),
    inter(FontWeight.SemiBold),
    inter(FontWeight.Bold),
)

private val DefaultTypography = Typography()

val CallerTypography: Typography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = InterFamily),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = InterFamily),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = InterFamily),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = InterFamily),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = InterFamily),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = InterFamily),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = InterFamily),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = InterFamily),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = InterFamily),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = InterFamily),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = InterFamily),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = InterFamily),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = InterFamily),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = InterFamily),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = InterFamily),
)

private val CallerDarkColorScheme = darkColorScheme(
    primary = CallerColors.TextPrimary,
    onPrimary = CallerColors.OnLight,
    primaryContainer = CallerColors.SurfaceElevated,
    onPrimaryContainer = CallerColors.TextPrimary,
    secondary = CallerColors.TextSecondary,
    onSecondary = CallerColors.OnLight,
    secondaryContainer = CallerColors.Surface,
    onSecondaryContainer = CallerColors.TextPrimary,
    tertiary = CallerColors.TextPrimary,
    onTertiary = CallerColors.OnLight,
    background = CallerColors.Background,
    onBackground = CallerColors.TextPrimary,
    surface = CallerColors.Surface,
    onSurface = CallerColors.TextPrimary,
    surfaceVariant = CallerColors.SurfaceElevated,
    onSurfaceVariant = CallerColors.TextSecondary,
    surfaceContainer = CallerColors.Surface,
    surfaceContainerHigh = CallerColors.SurfaceElevated,
    surfaceContainerHighest = CallerColors.SurfaceElevated,
    outline = CallerColors.Border,
    outlineVariant = CallerColors.Border,
    error = CallerColors.Danger,
    onError = Color.White,
    scrim = Color(0xCC000000),
)

private val CallerShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Caller is dark by design, regardless of the system light/dark setting. */
@Composable
fun CallerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CallerDarkColorScheme,
        typography = CallerTypography,
        shapes = CallerShapes,
        content = content,
    )
}
