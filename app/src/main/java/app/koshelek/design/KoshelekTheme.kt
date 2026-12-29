package app.koshelek.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = KoshelekPalette.Light.primary,
    onPrimary = KoshelekPalette.Light.onPrimary,
    primaryContainer = KoshelekPalette.Light.primaryContainer,
    onPrimaryContainer = KoshelekPalette.Light.onPrimaryContainer,
    secondary = KoshelekPalette.Light.secondary,
    onSecondary = KoshelekPalette.Light.onSecondary,
    secondaryContainer = KoshelekPalette.Light.secondaryContainer,
    onSecondaryContainer = KoshelekPalette.Light.onSecondaryContainer,
    error = KoshelekPalette.Light.error,
    onError = KoshelekPalette.Light.onError,
    errorContainer = KoshelekPalette.Light.errorContainer,
    onErrorContainer = KoshelekPalette.Light.onErrorContainer,
    background = KoshelekPalette.Light.background,
    onBackground = KoshelekPalette.Light.onSurface,
    surface = KoshelekPalette.Light.surface,
    onSurface = KoshelekPalette.Light.onSurface,
    onSurfaceVariant = KoshelekPalette.Light.onSurfaceVariant,
    surfaceContainerLowest = KoshelekPalette.Light.surfaceRaised,
    surfaceContainerLow = KoshelekPalette.Light.surface,
    surfaceContainer = KoshelekPalette.Light.surface,
    surfaceContainerHigh = KoshelekPalette.Light.surfaceContainerHigh,
    outline = KoshelekPalette.Light.outline,
    outlineVariant = KoshelekPalette.Light.outlineVariant,
)

private val DarkColors = darkColorScheme(
    primary = KoshelekPalette.Dark.primary,
    onPrimary = KoshelekPalette.Dark.onPrimary,
    primaryContainer = KoshelekPalette.Dark.primaryContainer,
    onPrimaryContainer = KoshelekPalette.Dark.onPrimaryContainer,
    secondary = KoshelekPalette.Dark.secondary,
    onSecondary = KoshelekPalette.Dark.onSecondary,
    secondaryContainer = KoshelekPalette.Dark.secondaryContainer,
    onSecondaryContainer = KoshelekPalette.Dark.onSecondaryContainer,
    error = KoshelekPalette.Dark.error,
    onError = KoshelekPalette.Dark.onError,
    errorContainer = KoshelekPalette.Dark.errorContainer,
    onErrorContainer = KoshelekPalette.Dark.onErrorContainer,
    background = KoshelekPalette.Dark.background,
    onBackground = KoshelekPalette.Dark.onSurface,
    surface = KoshelekPalette.Dark.surface,
    onSurface = KoshelekPalette.Dark.onSurface,
    onSurfaceVariant = KoshelekPalette.Dark.onSurfaceVariant,
    surfaceContainerLowest = KoshelekPalette.Dark.background,
    surfaceContainerLow = KoshelekPalette.Dark.surface,
    surfaceContainer = KoshelekPalette.Dark.surfaceRaised,
    surfaceContainerHigh = KoshelekPalette.Dark.surfaceContainerHigh,
    outline = KoshelekPalette.Dark.outline,
    outlineVariant = KoshelekPalette.Dark.outlineVariant,
)

private val KoshelekTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
)

private val KoshelekShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun KoshelekTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = KoshelekTypography,
        shapes = KoshelekShapes,
        content = content,
    )
}
