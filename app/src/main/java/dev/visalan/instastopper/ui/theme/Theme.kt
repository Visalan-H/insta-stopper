package dev.visalan.instastopper.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Colors: ColorScheme = darkColorScheme(
    primary = Palette.TextPrimary,
    onPrimary = Palette.Background,
    primaryContainer = Palette.Surface,
    onPrimaryContainer = Palette.TextPrimary,
    secondary = Palette.TextPrimary,
    onSecondary = Palette.Background,
    secondaryContainer = Palette.Surface,
    onSecondaryContainer = Palette.TextPrimary,
    tertiary = Palette.TextPrimary,
    onTertiary = Palette.Background,
    background = Palette.Background,
    onBackground = Palette.TextPrimary,
    surface = Palette.Background,
    onSurface = Palette.TextPrimary,
    surfaceVariant = Palette.Surface,
    onSurfaceVariant = Palette.TextSecondary,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Palette.Background,
    surfaceContainerLow = Palette.Surface,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.Surface,
    surfaceContainerHighest = Palette.Surface,
    outline = Palette.Outline,
    outlineVariant = Palette.Outline,
    error = Palette.TextPrimary,
    onError = Palette.Background,
    errorContainer = Palette.Surface,
    onErrorContainer = Palette.TextPrimary,
)

private fun style(size: Int, weight: FontWeight, lineHeight: Int) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

/** Few sizes: 32 headline, 22 title, 16 body, 13 label. */
private val AppTypography = Typography(
    displayLarge = style(56, FontWeight.Light, 64),
    headlineMedium = style(32, FontWeight.Medium, 40),
    titleLarge = style(22, FontWeight.Medium, 28),
    titleMedium = style(16, FontWeight.Medium, 24),
    bodyLarge = style(16, FontWeight.Normal, 24),
    bodyMedium = style(16, FontWeight.Normal, 24),
    labelLarge = style(16, FontWeight.Medium, 20),
    labelSmall = style(13, FontWeight.Normal, 16),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun InstaStopperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, shapes = AppShapes, content = content)
}

/** Filled off-white button. */
@Composable
fun primaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = Palette.TextPrimary,
    contentColor = Palette.Background,
    disabledContainerColor = Palette.Outline,
    disabledContentColor = Palette.TextDisabled,
)

/**
 * Editorial type for the reading screens: serif for book titles and headings, small spaced
 * capitals for section labels. The serif is the system one, so it adds nothing to the APK.
 */
object Editorial {
    val Heading = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 38.sp)
    val Title = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 28.sp)
    val Brand = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp)
    val Label = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 1.6.sp)
    val Link = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp)
}
