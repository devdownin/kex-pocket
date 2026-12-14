package com.kex.pocket.core.designsystem.components

import android.graphics.RuntimeShader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion

private const val COSMIC_NEBULA_AGSL = """
    uniform float2 uResolution;
    uniform float uTime;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
        float2 c1 = float2(0.22 + 0.08 * sin(uTime * 0.6), 0.14 + 0.05 * cos(uTime * 0.5));
        float2 c2 = float2(0.84 + 0.06 * cos(uTime * 0.45), 0.78 + 0.06 * sin(uTime * 0.55));
        float d1 = length(uv - c1);
        float d2 = length(uv - c2);
        float g1 = exp(-d1 * d1 * 5.5);
        float g2 = exp(-d2 * d2 * 4.8);
        half3 baseCol = half3(0.027, 0.043, 0.071);
        half3 cyanGlow = half3(0.133, 0.827, 0.933) * half(g1 * 0.16);
        half3 blueGlow = half3(0.231, 0.510, 0.965) * half(g2 * 0.14);
        return half4(baseCol + cyanGlow + blueGlow, 1.0);
    }
"""

@Composable
fun CosmicGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    val shader = remember { RuntimeShader(COSMIC_NEBULA_AGSL) }

    val shaderTime: Float = if (reducedMotion || !colors.isDark) {
        0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "agslNebula")
        val t by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "uTime"
        )
        t
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.background, colors.backgroundDeep, colors.background)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (colors.isDark) {
                shader.setFloatUniform("uResolution", size.width, size.height)
                shader.setFloatUniform("uTime", shaderTime)
                drawRect(brush = ShaderBrush(shader))
            }

            val gridStep = 44.dp.toPx()
            val lineColor = if (colors.isDark) {
                colors.cyan.copy(alpha = 0.048f)
            } else {
                colors.outline.copy(alpha = 0.25f)
            }

            // Subtle isometric diagonal lines for aerospace/SRE depth
            var x = -size.height
            while (x < size.width + size.height) {
                drawLine(
                    color = lineColor,
                    start = Offset(x, 0f),
                    end = Offset(x + size.height * 0.6f, size.height),
                    strokeWidth = 1f
                )
                drawLine(
                    color = lineColor,
                    start = Offset(x, size.height),
                    end = Offset(x + size.height * 0.6f, 0f),
                    strokeWidth = 1f
                )
                x += gridStep * 1.8f
            }
        }
        content()
    }
}

@Composable
fun KexGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalKexColors.current
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val borderColor = accentColor?.copy(alpha = if (colors.isDark) 0.58f else 0.72f)
        ?: colors.outline.copy(alpha = if (colors.isDark) 0.85f else 1f)

    val backgroundBrush = if (colors.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                accentColor?.copy(alpha = 0.10f) ?: colors.surfaceElevated.copy(alpha = 0.85f),
                colors.surface.copy(alpha = 0.94f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                colors.surface,
                accentColor?.copy(alpha = 0.04f) ?: colors.surface
            )
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundBrush)
            .border(BorderStroke(1.dp, borderColor), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    val alpha = if (reducedMotion) {
        0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val anim by transition.animateFloat(
            initialValue = 0.18f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shimmerAlpha"
        )
        anim
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.outline.copy(alpha = alpha))
    )
}
