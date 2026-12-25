package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion

/** Fond fixe : rien n'y bouge, pour que seul un changement d'état attire l'œil. */
@Composable
fun KexBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalKexColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        content = content
    )
}

@Composable
fun KexGlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    cornerRadius: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(12.dp),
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
