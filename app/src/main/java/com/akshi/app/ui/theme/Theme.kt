package com.akshi.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.akshi.app.R
import com.akshi.app.data.AppLanguage
import com.akshi.app.data.AppTheme

/** Reem's "Warm Cream" palette. Status colours always come with an icon, words, voice and vibration. */
@Immutable
data class AkshiColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    val textSecondary: Color,
    val action: Color,
    val onAction: Color,
    val accentSubtle: Color,
    val allergen: Color,
    val safe: Color,
    val caution: Color,
    val neutral: Color,
    val hairline: Color,
    val glow: Color,
    val isDark: Boolean,
    val isHighContrast: Boolean,
)

val LightColors = AkshiColors(
    background = Color(0xFFFFF8E7),
    surface = Color(0xFFF6EDD6),
    text = Color(0xFF1A1A1A),
    textSecondary = Color(0xFF5C5C5C),
    action = Color(0xFF004D99),
    onAction = Color(0xFFFFF8E7),
    accentSubtle = Color(0xFFDDE7F2),
    allergen = Color(0xFFB3261E),
    safe = Color(0xFF1E6B3A),
    caution = Color(0xFF8A5300),
    neutral = Color(0xFF6B6B6B),
    hairline = Color(0xFFE2D6BC),
    glow = Color(0x33004D99),
    isDark = false,
    isHighContrast = false,
)

val DarkColors = AkshiColors(
    background = Color(0xFF1C1814),
    surface = Color(0xFF2A241E),
    text = Color(0xFFFFF8E7),
    textSecondary = Color(0xFFBDB6A8),
    action = Color(0xFF7DB8F0),
    onAction = Color(0xFF1C1814),
    accentSubtle = Color(0xFF243444),
    allergen = Color(0xFFFF8A80),
    safe = Color(0xFF6FCF97),
    caution = Color(0xFFFFC857),
    neutral = Color(0xFFA39C90),
    hairline = Color(0xFF3D352C),
    glow = Color(0x337DB8F0),
    isDark = true,
    isHighContrast = false,
)

val HighContrastColors = AkshiColors(
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    text = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFFFFFFF),
    action = Color(0xFFFFD60A),
    onAction = Color(0xFF000000),
    accentSubtle = Color(0xFF2B2500),
    allergen = Color(0xFFFF6B6B),
    safe = Color(0xFF4ADE80),
    caution = Color(0xFFFFB020),
    neutral = Color(0xFFFFFFFF),
    hairline = Color(0xFFFFFFFF),
    glow = Color(0x00000000),
    isDark = true,
    isHighContrast = true,
)

val LocalAkshiColors = staticCompositionLocalOf { LightColors }

private val Manrope = FontFamily(
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
    Font(R.font.manrope_800, FontWeight.ExtraBold),
)
private val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
)
private val Mukta = FontFamily(
    Font(R.font.mukta_400, FontWeight.Normal),
    Font(R.font.mukta_500, FontWeight.Medium),
    Font(R.font.mukta_700, FontWeight.Bold),
)
private val MuktaMahee = FontFamily(
    Font(R.font.mukta_mahee_400, FontWeight.Normal),
    Font(R.font.mukta_mahee_500, FontWeight.Medium),
    Font(R.font.mukta_mahee_700, FontWeight.Bold),
)

private fun typography(language: AppLanguage, bold: Boolean): Typography {
    val heading = when (language) {
        AppLanguage.ENGLISH -> Manrope
        AppLanguage.HINDI -> Mukta
        AppLanguage.PUNJABI -> MuktaMahee
    }
    val body = when (language) {
        AppLanguage.ENGLISH -> Inter
        AppLanguage.HINDI -> Mukta
        AppLanguage.PUNJABI -> MuktaMahee
    }
    val bodyWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    val labelWeight = if (bold) FontWeight.Bold else FontWeight.Medium
    return Typography(
        displayLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
        headlineLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
        headlineMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
        headlineSmall = TextStyle(fontFamily = heading, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
        titleLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontFamily = heading, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp),
        bodyLarge = TextStyle(fontFamily = body, fontWeight = bodyWeight, fontSize = 18.sp, lineHeight = 28.sp),
        bodyMedium = TextStyle(fontFamily = body, fontWeight = bodyWeight, fontSize = 16.sp, lineHeight = 24.sp),
        labelLarge = TextStyle(fontFamily = heading, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
        labelMedium = TextStyle(fontFamily = body, fontWeight = labelWeight, fontSize = 14.sp, lineHeight = 20.sp),
        labelSmall = TextStyle(fontFamily = body, fontWeight = labelWeight, fontSize = 12.sp, lineHeight = 16.sp),
    )
}

fun colorsFor(theme: AppTheme, systemDark: Boolean): AkshiColors = when (theme) {
    AppTheme.LIGHT -> LightColors
    AppTheme.DARK -> DarkColors
    AppTheme.HIGH_CONTRAST -> HighContrastColors
    // Reem: the app is always Light unless the user changes it in Settings; it never follows the phone.
    AppTheme.SYSTEM -> LightColors
}

@Composable
fun AkshiTheme(
    colors: AkshiColors,
    language: AppLanguage,
    boldText: Boolean,
    content: @Composable () -> Unit,
) {
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.action, onPrimary = colors.onAction,
            background = colors.background, onBackground = colors.text,
            surface = colors.background, onSurface = colors.text,
            surfaceVariant = colors.surface, onSurfaceVariant = colors.textSecondary,
            error = colors.allergen, outline = colors.hairline,
        )
    } else {
        lightColorScheme(
            primary = colors.action, onPrimary = colors.onAction,
            background = colors.background, onBackground = colors.text,
            surface = colors.background, onSurface = colors.text,
            surfaceVariant = colors.surface, onSurfaceVariant = colors.textSecondary,
            error = colors.allergen, outline = colors.hairline,
        )
    }
    CompositionLocalProvider(LocalAkshiColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = typography(language, boldText), content = content)
    }
}

object Akshi {
    val colors: AkshiColors
        @Composable get() = LocalAkshiColors.current
}
