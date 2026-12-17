package com.messages.app.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.ThemeMode

val DisplayFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

val MessagesTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val MessagesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun accentSeedColor(palette: AccentPalette): Color = when (palette) {
    AccentPalette.COBALT_BLUE -> Color(0xFF0F4C81)
    AccentPalette.EMERALD_MINT -> Color(0xFF0E7C66)
    AccentPalette.AMBER_SUN -> Color(0xFFB45309)
    AccentPalette.CRIMSON_ROSE -> Color(0xFFBE123C)
    AccentPalette.VIOLET_DUSK -> Color(0xFF5B21B6)
}

private fun lightSchemeForPalette(palette: AccentPalette): ColorScheme = when (palette) {
    AccentPalette.COBALT_BLUE -> lightColorScheme(
        primary = Color(0xFF0F4C81),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD6E6FF),
        onPrimaryContainer = Color(0xFF001C3A),
        secondary = Color(0xFF0284C7),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0F2FE),
        onSecondaryContainer = Color(0xFF082F49),
        tertiary = Color(0xFF0F766E),
        background = Color(0xFFF7F9FC),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFF7F9FC),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE8EEF5),
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF1F5F9),
        surfaceContainer = Color(0xFFE9EFF6),
        surfaceContainerHigh = Color(0xFFE1E8F0)
    )
    AccentPalette.EMERALD_MINT -> lightColorScheme(
        primary = Color(0xFF0E7C66),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFC8F5E8),
        onPrimaryContainer = Color(0xFF002119),
        secondary = Color(0xFF0F766E),
        secondaryContainer = Color(0xFFCCFBF1),
        onSecondaryContainer = Color(0xFF042F2E),
        background = Color(0xFFF6FAF9),
        surface = Color(0xFFF6FAF9),
        surfaceContainerLow = Color(0xFFEEF6F4),
        surfaceContainer = Color(0xFFE5F1EE)
    )
    AccentPalette.AMBER_SUN -> lightColorScheme(
        primary = Color(0xFFB45309),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFEF3C7),
        onPrimaryContainer = Color(0xFF451A03),
        secondary = Color(0xFFD97706),
        secondaryContainer = Color(0xFFFFEDD5),
        onSecondaryContainer = Color(0xFF431407),
        background = Color(0xFFFCF9F5),
        surface = Color(0xFFFCF9F5)
    )
    AccentPalette.CRIMSON_ROSE -> lightColorScheme(
        primary = Color(0xFFBE123C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE4E6),
        onPrimaryContainer = Color(0xFF4C0519),
        secondary = Color(0xFFE11D48),
        secondaryContainer = Color(0xFFFCE7F3),
        onSecondaryContainer = Color(0xFF500724),
        background = Color(0xFFFDF8F9),
        surface = Color(0xFFFDF8F9)
    )
    AccentPalette.VIOLET_DUSK -> lightColorScheme(
        primary = Color(0xFF5B21B6),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEDE9FE),
        onPrimaryContainer = Color(0xFF2E1065),
        secondary = Color(0xFF7C3AED),
        secondaryContainer = Color(0xFFF3E8FF),
        onSecondaryContainer = Color(0xFF3B0764),
        background = Color(0xFFFAF8FD),
        surface = Color(0xFFFAF8FD)
    )
}

private fun darkSchemeForPalette(palette: AccentPalette): ColorScheme = when (palette) {
    AccentPalette.COBALT_BLUE -> darkColorScheme(
        primary = Color(0xFF90C8FF),
        onPrimary = Color(0xFF00315B),
        primaryContainer = Color(0xFF0A3D6B),
        onPrimaryContainer = Color(0xFFD6E6FF),
        secondary = Color(0xFF7DD3FC),
        onSecondary = Color(0xFF082F49),
        secondaryContainer = Color(0xFF0C4A6E),
        onSecondaryContainer = Color(0xFFE0F2FE),
        tertiary = Color(0xFF5EEAD4),
        background = Color(0xFF0B111A),
        onBackground = Color(0xFFE2E8F0),
        surface = Color(0xFF0B111A),
        onSurface = Color(0xFFE2E8F0),
        surfaceVariant = Color(0xFF1E293B),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerLowest = Color(0xFF070C14),
        surfaceContainerLow = Color(0xFF111926),
        surfaceContainer = Color(0xFF162030),
        surfaceContainerHigh = Color(0xFF1E2B3E)
    )
    AccentPalette.EMERALD_MINT -> darkColorScheme(
        primary = Color(0xFF6EE7B7),
        onPrimary = Color(0xFF00382B),
        primaryContainer = Color(0xFF065F46),
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = Color(0xFF5EEAD4),
        background = Color(0xFF081412),
        surface = Color(0xFF081412),
        surfaceContainerLow = Color(0xFF0E1E1B),
        surfaceContainer = Color(0xFF132724)
    )
    AccentPalette.AMBER_SUN -> darkColorScheme(
        primary = Color(0xFFFCD34D),
        onPrimary = Color(0xFF451A03),
        primaryContainer = Color(0xFF78350F),
        onPrimaryContainer = Color(0xFFFEF3C7),
        secondary = Color(0xFFFDBA74),
        background = Color(0xFF14100B),
        surface = Color(0xFF14100B)
    )
    AccentPalette.CRIMSON_ROSE -> darkColorScheme(
        primary = Color(0xFFFDA4AF),
        onPrimary = Color(0xFF4C0519),
        primaryContainer = Color(0xFF881337),
        onPrimaryContainer = Color(0xFFFFE4E6),
        secondary = Color(0xFFF9A8D4),
        background = Color(0xFF150B0E),
        surface = Color(0xFF150B0E)
    )
    AccentPalette.VIOLET_DUSK -> darkColorScheme(
        primary = Color(0xFFC4B5FD),
        onPrimary = Color(0xFF2E1065),
        primaryContainer = Color(0xFF4C1D95),
        onPrimaryContainer = Color(0xFFEDE9FE),
        secondary = Color(0xFFD8B4FE),
        background = Color(0xFF100C18),
        surface = Color(0xFF100C18)
    )
}

private fun ColorScheme.withAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0D12),
    surfaceContainer = Color(0xFF11161F),
    surfaceContainerHigh = Color(0xFF18202C),
    surfaceContainerHighest = Color(0xFF212B3A),
    surfaceVariant = Color(0xFF18202C)
)

@Composable
fun MessagesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.COBALT_BLUE,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkSchemeForPalette(accentPalette)
        else -> lightSchemeForPalette(accentPalette)
    }

    val colorScheme = if (isDark && amoledBlack) baseScheme.withAmoledBlack() else baseScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MessagesTypography,
        shapes = MessagesShapes,
        content = content
    )
}
