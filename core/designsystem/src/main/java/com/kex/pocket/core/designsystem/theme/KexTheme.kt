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
    val slate: Color,
    /** Texte posé sur un aplat plein de couleur d'état (bouton, pastille). */
    val onAccent: Color
)

/** Alias de marque ARGOS pour `KexColorTokens` (compatibilité descendante conservée). */
typealias ArgosColorTokens = KexColorTokens

val DarkKexColors = KexColorTokens(
    isDark = true,
    background = Color(0xFF0C1117),
    backgroundDeep = Color(0xFF070B10),
    surface = Color(0xFF141B24),
    surfaceElevated = Color(0xFF1D2632),
    surfaceGlass = Color(0xCC141B24),
    outline = Color(0xFF2B3645),
    outlineGlow = Color(0xFF6CC9BD),
    onSurfacePrimary = Color(0xFFE7ECF2),
    onSurfaceSecondary = Color(0xFFA5B1C0),
    cyan = Color(0xFF6CC9BD),
    electricBlue = Color(0xFF56A8FF),
    indigo = Color(0xFFA5B4FC),
    emerald = Color(0xFF6DDB9A),
    amber = Color(0xFFF3BD62),
    crimson = Color(0xFFF79292),
    violet = Color(0xFFC4B5FD),
    slate = Color(0xFFA5B1C0),
    onAccent = Color(0xFF06231F)
)

val LightKexColors = KexColorTokens(
    isDark = false,
    background = Color(0xFFF3F6FA),
    backgroundDeep = Color(0xFFEAEFF5),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEAEFF5),
    surfaceGlass = Color(0xF2FFFFFF),
    outline = Color(0xFFD3DBE5),
    outlineGlow = Color(0xFF0F6F68),
    onSurfacePrimary = Color(0xFF17212E),
    onSurfaceSecondary = Color(0xFF4A586A),
    cyan = Color(0xFF0F6F68),
    electricBlue = Color(0xFF0F6F68),
    indigo = Color(0xFF4338CA),
    emerald = Color(0xFF17693D),
    amber = Color(0xFF8A4B00),
    crimson = Color(0xFFB42332),
    violet = Color(0xFF683CB8),
    slate = Color(0xFF4A586A),
    onAccent = Color.White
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
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun ArgosPocketTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) = KexTheme(darkTheme = darkTheme, content = content)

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
            onPrimary = tokens.onAccent,
            secondary = tokens.electricBlue,
            onSecondary = Color.White,
            // Sans ces deux jetons, Material pose son violet par défaut sur les filtres actifs.
            secondaryContainer = tokens.surfaceElevated,
            onSecondaryContainer = tokens.onSurfacePrimary,
            tertiary = tokens.emerald,
            background = tokens.background,
            onBackground = tokens.onSurfacePrimary,
            surface = tokens.surface,
            onSurface = tokens.onSurfacePrimary,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceSecondary,
            outline = tokens.outline,
            error = tokens.crimson,
            onError = tokens.onAccent
        )
    } else {
        lightColorScheme(
            primary = tokens.cyan,
            onPrimary = Color.White,
            secondary = tokens.electricBlue,
            onSecondary = Color.White,
            // Sans ces deux jetons, Material pose son violet par défaut sur les filtres actifs.
            secondaryContainer = tokens.surfaceElevated,
            onSecondaryContainer = tokens.onSurfacePrimary,
            tertiary = tokens.emerald,
            background = tokens.background,
            onBackground = tokens.onSurfacePrimary,
            surface = tokens.surface,
            onSurface = tokens.onSurfacePrimary,
            surfaceVariant = tokens.surfaceElevated,
            onSurfaceVariant = tokens.onSurfaceSecondary,
            outline = tokens.outline,
            error = tokens.crimson,
            onError = tokens.onAccent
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
