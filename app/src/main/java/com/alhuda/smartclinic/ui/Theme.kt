package com.alhuda.smartclinic.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.alhuda.smartclinic.R

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_semibold, FontWeight.Medium),
    Font(R.font.cairo_bold, FontWeight.Bold),
)

class Palette(
    val card: Brush,
    val border: Color,
    val gold: Color,
    val goldSoft: Color,
    val owed: Color,     // متبقي موجب (عليه)
    val credit: Color,   // دائن (له)
    val muted: Color,
    val header: Brush,
    val dark: Boolean,
)

val LocalPalette = staticCompositionLocalOf {
    Palette(Brush.linearGradient(listOf(Color.White, Color(0xFFF3EEE3))), Color(0xFFD9C38E), Color(0xFFA8823A),
        Color(0xFFF3E7CC), Color(0xFFB03A2E), Color(0xFF1E7A46), Color(0xFF7A7468),
        Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1E6CB), Color(0xFFFFFFFF))), false)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFFA8823A), onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E7CC), onPrimaryContainer = Color(0xFF3F3113),
    secondary = Color(0xFF8C7A55), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE6D2), onSecondaryContainer = Color(0xFF3A301B),
    background = Color(0xFFF7F5F0), onBackground = Color(0xFF1F1C16),
    surface = Color(0xFFFBFAF7), onSurface = Color(0xFF1F1C16),
    surfaceVariant = Color(0xFFF1ECE1), onSurfaceVariant = Color(0xFF5E5646),
    outline = Color(0xFFD9C38E), outlineVariant = Color(0xFFE8DCC0),
    error = Color(0xFFB03A2E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFDDBE76), onPrimary = Color(0xFF2B2208),
    primaryContainer = Color(0xFF3A3220), onPrimaryContainer = Color(0xFFF3E2B6),
    secondary = Color(0xFFC9B78E), onSecondary = Color(0xFF2B2310),
    secondaryContainer = Color(0xFF2E2A22), onSecondaryContainer = Color(0xFFEDE1C4),
    background = Color(0xFF111214), onBackground = Color(0xFFEDEAE3),
    surface = Color(0xFF17181B), onSurface = Color(0xFFEDEAE3),
    surfaceVariant = Color(0xFF23242A), onSurfaceVariant = Color(0xFFBDB6A6),
    outline = Color(0xFF6E5D35), outlineVariant = Color(0xFF3D3628),
    error = Color(0xFFFF8A7A),
)

private fun typography(): Typography {
    val t = Typography()
    fun TextStyle.c() = copy(fontFamily = Cairo)
    return Typography(
        displayLarge = t.displayLarge.c(), displayMedium = t.displayMedium.c(), displaySmall = t.displaySmall.c(),
        headlineLarge = t.headlineLarge.c(), headlineMedium = t.headlineMedium.c(), headlineSmall = t.headlineSmall.c(),
        titleLarge = t.titleLarge.c().copy(fontWeight = FontWeight.Bold), titleMedium = t.titleMedium.c().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.c().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.c(), bodyMedium = t.bodyMedium.c(), bodySmall = t.bodySmall.c(),
        labelLarge = t.labelLarge.c().copy(fontWeight = FontWeight.SemiBold), labelMedium = t.labelMedium.c(), labelSmall = t.labelSmall.c(),
    )
}

@Composable
fun AlhudaTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val palette = if (dark) Palette(
        card = Brush.linearGradient(listOf(Color(0xFF1F2024), Color(0xFF18191C), Color(0xFF22211D))),
        border = Color(0xFF5E5030), gold = Color(0xFFDDBE76), goldSoft = Color(0xFF3A3220),
        owed = Color(0xFFFF8A7A), credit = Color(0xFF6FD49A), muted = Color(0xFF9A9384),
        header = Brush.linearGradient(listOf(Color(0xFF1C1D21), Color(0xFF2C2719), Color(0xFF1C1D21))), dark = true,
    ) else LocalPalette.current
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = typography(), content = content)
    }
}
