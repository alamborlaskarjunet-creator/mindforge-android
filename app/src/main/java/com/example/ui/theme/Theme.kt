package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
    DARK, LIGHT, SYSTEM
}

@Immutable
data class MindForgeExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cyanAccent: Color,
    val violetAccent: Color,
    val cardBorder: Color,
    val subtleCard: Color,
    val isDark: Boolean,
)

private val DarkExtendedColors = MindForgeExtendedColors(
    success = MintSuccess,
    successContainer = MintSuccessContainer,
    warning = AmberWarn,
    warningContainer = AmberWarnContainer,
    cyanAccent = CyanSpark,
    violetAccent = VioletGlow,
    cardBorder = NavyOutline,
    subtleCard = NavySurface,
    isDark = true,
)

private val LightExtendedColors = MindForgeExtendedColors(
    success = SuccessLight,
    successContainer = SuccessContainerLight,
    warning = WarnLight,
    warningContainer = WarnContainerLight,
    cyanAccent = BluePrimaryLight,
    violetAccent = VioletPrimaryLight,
    cardBorder = LightOutline,
    subtleCard = LightElevated,
    isDark = false,
)

val LocalMindForgeColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueSoft,
    onPrimaryContainer = CyanSpark,
    secondary = NeuralViolet,
    onSecondary = Color.White,
    secondaryContainer = VioletSoft,
    onSecondaryContainer = VioletGlow,
    tertiary = CyanSpark,
    onTertiary = NavyVoid,
    background = NavyVoid,
    onBackground = TextPrimaryDark,
    surface = NavyDeep,
    onSurface = TextPrimaryDark,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = NavyVoid,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavyCard,
    surfaceContainerHighest = NavyElevated,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = CoralError,
    onError = NavyVoid,
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralError,
)

private val LightColorScheme = lightColorScheme(
    primary = BluePrimaryLight,
    onPrimary = Color.White,
    primaryContainer = BlueContainerLight,
    onPrimaryContainer = BluePrimaryLight,
    secondary = VioletPrimaryLight,
    onSecondary = Color.White,
    secondaryContainer = VioletContainerLight,
    onSecondaryContainer = VioletPrimaryLight,
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightCard,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightElevated,
    surfaceContainerHighest = Color(0xFFE2E9F5),
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorLight,
)

val MindForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MindForgeTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    textScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors
    val scaledTypography = if (textScale == 1.0f) MindForgeTypography else MindForgeTypography.copy(
        displayLarge = MindForgeTypography.displayLarge.copy(fontSize = MindForgeTypography.displayLarge.fontSize * textScale),
        displaySmall = MindForgeTypography.displaySmall.copy(fontSize = MindForgeTypography.displaySmall.fontSize * textScale),
        headlineMedium = MindForgeTypography.headlineMedium.copy(fontSize = MindForgeTypography.headlineMedium.fontSize * textScale),
        headlineSmall = MindForgeTypography.headlineSmall.copy(fontSize = MindForgeTypography.headlineSmall.fontSize * textScale),
        titleLarge = MindForgeTypography.titleLarge.copy(fontSize = MindForgeTypography.titleLarge.fontSize * textScale),
        titleMedium = MindForgeTypography.titleMedium.copy(fontSize = MindForgeTypography.titleMedium.fontSize * textScale),
        titleSmall = MindForgeTypography.titleSmall.copy(fontSize = MindForgeTypography.titleSmall.fontSize * textScale),
        bodyLarge = MindForgeTypography.bodyLarge.copy(fontSize = MindForgeTypography.bodyLarge.fontSize * textScale),
        bodyMedium = MindForgeTypography.bodyMedium.copy(fontSize = MindForgeTypography.bodyMedium.fontSize * textScale),
        bodySmall = MindForgeTypography.bodySmall.copy(fontSize = MindForgeTypography.bodySmall.fontSize * textScale),
        labelLarge = MindForgeTypography.labelLarge.copy(fontSize = MindForgeTypography.labelLarge.fontSize * textScale),
        labelMedium = MindForgeTypography.labelMedium.copy(fontSize = MindForgeTypography.labelMedium.fontSize * textScale),
        labelSmall = MindForgeTypography.labelSmall.copy(fontSize = MindForgeTypography.labelSmall.fontSize * textScale),
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalMindForgeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography,
            shapes = MindForgeShapes,
            content = content,
        )
    }
}

object MindForgeTokens {
    val colors: MindForgeExtendedColors
        @Composable get() = LocalMindForgeColors.current
}
