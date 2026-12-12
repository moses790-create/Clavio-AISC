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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ClavioLightColorScheme = lightColorScheme(
    primary = ClavioCoralDeep,
    onPrimary = ClavioSparkWhite,
    primaryContainer = ClavioCoralSoft,
    onPrimaryContainer = Color(0xFF5D1905),
    secondary = ClavioMidnightNavy,
    onSecondary = ClavioSparkWhite,
    secondaryContainer = Color(0xFFDCE5F4),
    onSecondaryContainer = ClavioMidnightNavy,
    tertiary = ClavioGoldAccent,
    onTertiary = ClavioSparkWhite,
    tertiaryContainer = ClavioGoldContainerLight,
    onTertiaryContainer = Color(0xFF472C00),
    background = ClavioWarmIvory,
    onBackground = ClavioMidnightNavy,
    surface = ClavioCardLight,
    onSurface = ClavioMidnightNavy,
    surfaceVariant = ClavioSurfaceLowLight,
    onSurfaceVariant = ClavioMutedSlate,
    surfaceContainerLowest = ClavioCardLight,
    surfaceContainerLow = ClavioWarmIvory,
    surfaceContainer = ClavioSurfaceLowLight,
    surfaceContainerHigh = ClavioSurfaceContainerLight,
    outline = ClavioOutlineLight,
    outlineVariant = Color(0xFFE6E9EF),
    error = ClavioErrorLight,
    onError = ClavioSparkWhite
)

private val ClavioDarkColorScheme = darkColorScheme(
    primary = ClavioCoralSpark,
    onPrimary = ClavioMidnightNavy,
    primaryContainer = ClavioCoralDarkContainer,
    onPrimaryContainer = ClavioCoralOnDarkContainer,
    secondary = Color(0xFF8FB3E8),
    onSecondary = ClavioMidnightNavy,
    secondaryContainer = ClavioNavyElevated,
    onSecondaryContainer = Color(0xFFD8E6FA),
    tertiary = ClavioGoldLight,
    onTertiary = ClavioMidnightNavy,
    tertiaryContainer = ClavioGoldContainerDark,
    onTertiaryContainer = Color(0xFFFFDFA0),
    background = ClavioDeepNavy,
    onBackground = Color(0xFFF4F7FB),
    surface = ClavioMidnightNavy,
    onSurface = Color(0xFFF4F7FB),
    surfaceVariant = ClavioNavySurface,
    onSurfaceVariant = ClavioSoftSlate,
    surfaceContainerLowest = ClavioDeepNavy,
    surfaceContainerLow = ClavioMidnightNavy,
    surfaceContainer = ClavioNavySurface,
    surfaceContainerHigh = ClavioNavyElevated,
    outline = ClavioNavyOutline,
    outlineVariant = Color(0xFF1F3659),
    error = ClavioErrorDark,
    onError = Color(0xFF690005)
)

@Immutable
data class ClavioExtendedColors(
    val brandNavy: Color,
    val brandCoral: Color,
    val success: Color,
    val successContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val codeBackground: Color,
    val cardBorder: Color
)

private val LightExtendedColors = ClavioExtendedColors(
    brandNavy = ClavioMidnightNavy,
    brandCoral = ClavioCoralSpark,
    success = ClavioEmerald,
    successContainer = ClavioEmeraldContainerLight,
    gold = ClavioGoldAccent,
    goldContainer = ClavioGoldContainerLight,
    codeBackground = Color(0xFF101F36),
    cardBorder = Color(0xFFE2E5EC)
)

private val DarkExtendedColors = ClavioExtendedColors(
    brandNavy = ClavioMidnightNavy,
    brandCoral = ClavioCoralSpark,
    success = ClavioEmeraldLight,
    successContainer = ClavioEmeraldContainerDark,
    gold = ClavioGoldLight,
    goldContainer = ClavioGoldContainerDark,
    codeBackground = Color(0xFF060E1A),
    cardBorder = Color(0xFF21385B)
)

val LocalClavioColors = staticCompositionLocalOf { LightExtendedColors }

val ClavioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Composable
fun ClavioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) ClavioDarkColorScheme else ClavioLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalClavioColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClavioTypography,
            shapes = ClavioShapes,
            content = content
        )
    }
}
