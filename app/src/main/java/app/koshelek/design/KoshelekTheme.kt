package app.koshelek.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = KoshelekPalette.Light.primary,
    onPrimary = KoshelekPalette.Light.onPrimary,
    primaryContainer = KoshelekPalette.Light.primaryContainer,
    onPrimaryContainer = KoshelekPalette.Light.onPrimaryContainer,
    secondary = KoshelekPalette.Light.secondary,
    error = KoshelekPalette.Light.error,
    background = KoshelekPalette.Light.background,
    surface = KoshelekPalette.Light.surface,
    onSurface = KoshelekPalette.Light.onSurface,
    onSurfaceVariant = KoshelekPalette.Light.onSurfaceVariant,
    outline = KoshelekPalette.Light.outline,
)

private val DarkColors = darkColorScheme(
    primary = KoshelekPalette.Dark.primary,
    onPrimary = KoshelekPalette.Dark.onPrimary,
    primaryContainer = KoshelekPalette.Dark.primaryContainer,
    onPrimaryContainer = KoshelekPalette.Dark.onPrimaryContainer,
    secondary = KoshelekPalette.Dark.secondary,
    error = KoshelekPalette.Dark.error,
    background = KoshelekPalette.Dark.background,
    surface = KoshelekPalette.Dark.surface,
    onSurface = KoshelekPalette.Dark.onSurface,
    onSurfaceVariant = KoshelekPalette.Dark.onSurfaceVariant,
    outline = KoshelekPalette.Dark.outline,
)

private val KoshelekTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1.2).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
)

@Composable
fun KoshelekTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = KoshelekTypography,
        content = content,
    )
}
