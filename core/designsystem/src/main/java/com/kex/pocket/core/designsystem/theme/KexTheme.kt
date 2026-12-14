package com.kex.pocket.core.designsystem.theme

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class KexColorTokens(
    val isDark: Boolean,
    val background: Color,
    val backgroundDeep: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceGlass: Color,
    val outline: Color,
    val outlineGlow: Color,
    val onSurfacePrimary: Color,
    val onSurfaceSecondary: Color,
    val cyan: Color,
    val electricBlue: Color,
    val indigo: Color,
    val emerald: Color,
    val amber: Color,
    val crimson: Color,
    val violet: Color,
    val slate: Color
)

val DarkKexColors = KexColorTokens(
    isDark = true,
    background = Color(0xFF070B12),
    backgroundDeep = Color(0xFF04070D),
    surface = Color(0xFF0F1624),
    surfaceElevated = Color(0xFF162033),
    surfaceGlass = Color(0xCC121B2D),
    outline = Color(0xFF26354D),
    outlineGlow = Color(0xFF38BDF8),
    onSurfacePrimary = Color(0xFFF1F5F9),
    onSurfaceSecondary = Color(0xFF94A3B8),
    cyan = Color(0xFF22D3EE),
    electricBlue = Color(0xFF3B82F6),
    indigo = Color(0xFF6366F1),
    emerald = Color(0xFF10B981),
    amber = Color(0xFFF59E0B),
    crimson = Color(0xFFEF4444),
    violet = Color(0xFF8B5CF6),
    slate = Color(0xFF64748B)
)

val LightKexColors = KexColorTokens(
    isDark = false,
    background = Color(0xFFF4F7FB),
    backgroundDeep = Color(0xFFE8EFF7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF1F5F9),
    surfaceGlass = Color(0xF2FFFFFF),
    outline = Color(0xFFCBD5E1),
    outlineGlow = Color(0xFF0284C7),
    onSurfacePrimary = Color(0xFF0F172A),
    onSurfaceSecondary = Color(0xFF475569),
    cyan = Color(0xFF0891B2),
    electricBlue = Color(0xFF2563EB),
    indigo = Color(0xFF4F46E5),
    emerald = Color(0xFF059669),
    amber = Color(0xFFD97706),
    crimson = Color(0xFFDC2626),
    violet = Color(0xFF7C3AED),
    slate = Color(0xFF475569)
)

val LocalKexColors = staticCompositionLocalOf { DarkKexColors }
val LocalReducedMotion = staticCompositionLocalOf { false }

val KexMonoFamily: FontFamily = FontFamily.Monospace

private val KexTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.4.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = KexMonoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.6.sp
    ),
    labelSmall = TextStyle(
        fontFamily = KexMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.5.sp
    )
)

@Composable
fun KexTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val tokens = if (darkTheme) DarkKexColors else LightKexColors

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.cyan,
            onPrimary = Color(0xFF04101A),
            secondary = tokens.electricBlue,
            onSecondary = Color.White,
            tertiary = tokens.emerald,
            background = tokens.background,
            onBackground = tokens.onSurfacePrimary,
            surface = tokens.surface,
            onSurface = tokens.onSurfacePrimary,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceSecondary,
            outline = tokens.outline,
            error = tokens.crimson,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = tokens.electricBlue,
            onPrimary = Color.White,
            secondary = tokens.cyan,
            onSecondary = Color.White,
            tertiary = tokens.emerald,
            background = tokens.background,
            onBackground = tokens.onSurfacePrimary,
            surface = tokens.surface,
            onSurface = tokens.onSurfacePrimary,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceSecondary,
            outline = tokens.outline,
            error = tokens.crimson,
            onError = Color.White
        )
    }

    CompositionLocalProvider(
        LocalKexColors provides tokens,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KexTypography,
            content = content
        )
    }
}
