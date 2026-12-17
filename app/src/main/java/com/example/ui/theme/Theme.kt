package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AquaRootExtendedColors(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val waterAccent: Color,
    val waterContainer: Color,
    val dryWarning: Color,
    val dryContainer: Color,
    val criticalAlert: Color,
    val criticalContainer: Color,
    val optimalGreen: Color,
    val optimalContainer: Color,
    val codeBackground: Color
)

private val DarkExtendedColors = AquaRootExtendedColors(
    isDark = true,
    glassSurface = Color(0xCC0F1C18),
    glassBorder = SlateBorderDark,
    glassHighlight = Color(0x3310B981),
    waterAccent = AquaCyanLight,
    waterContainer = AquaTintDark,
    dryWarning = AmberDry,
    dryContainer = AmberContainerDark,
    criticalAlert = CoralAlert,
    criticalContainer = CoralContainerDark,
    optimalGreen = EmeraldNeon,
    optimalContainer = EmeraldTintDark,
    codeBackground = Color(0xFF050A08)
)

private val LightExtendedColors = AquaRootExtendedColors(
    isDark = false,
    glassSurface = Color(0xEBFFFFFF),
    glassBorder = BotanicalBorderLight,
    glassHighlight = Color(0x1F047857),
    waterAccent = AquaDeep,
    waterContainer = AquaTintLight,
    dryWarning = Color(0xFFD97706),
    dryContainer = AmberContainerLight,
    criticalAlert = Color(0xFFDC2626),
    criticalContainer = CoralContainerLight,
    optimalGreen = EmeraldDeep,
    optimalContainer = EmeraldTintLight,
    codeBackground = Color(0xFF0B1612)
)

val LocalAquaRootColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldNeon,
    onPrimary = Color(0xFF022C22),
    primaryContainer = EmeraldTintDark,
    onPrimaryContainer = EmeraldGlow,
    secondary = AquaCyan,
    onSecondary = Color(0xFF03242B),
    secondaryContainer = AquaTintDark,
    onSecondaryContainer = AquaCyanLight,
    tertiary = AmberDry,
    onTertiary = Color(0xFF2B1902),
    background = SlateObsidian,
    onBackground = TextPrimaryDark,
    surface = SlateCardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SlateElevatedDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = SlateBorderDark,
    error = CoralAlert,
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldTintLight,
    onPrimaryContainer = EmeraldForest,
    secondary = AquaDeep,
    onSecondary = Color.White,
    secondaryContainer = AquaTintLight,
    onSecondaryContainer = Color(0xFF083344),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = BotanicalMist,
    onBackground = TextPrimaryLight,
    surface = BotanicalCardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = BotanicalSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = BotanicalBorderLight,
    error = Color(0xFFDC2626),
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val AquaRootShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AquaRootTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalAquaRootColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AquaRootTypography,
            shapes = AquaRootShapes,
            content = content
        )
    }
}
