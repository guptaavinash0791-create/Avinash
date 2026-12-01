package com.example.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LavenderCanvas
import com.example.ui.theme.LavenderCanvasTop
import com.example.ui.theme.LavenderGlowSoft
import com.example.ui.theme.LavenderMist
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class FloatingPetalSpec(
    val xFraction: Float,
    val yFraction: Float,
    val radiusPx: Float,
    val baseRotation: Float,
    val driftSpeed: Float,
    val alpha: Float
)

/**
 * Pastel lavender & purple gradient backdrop with soft ambient glows and lightweight
 * drifting lavender petals matching the reference Mikasa anime aesthetic.
 */
@Composable
fun PastelLavenderBackdrop(
    animationsEnabled: Boolean = true,
    showPetals: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isLight = bgColor.luminance() > 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val transition = rememberInfiniteTransition(label = "pastel_backdrop_motion")
    val driftProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "petal_drift"
    )

    val petals = remember {
        listOf(
            FloatingPetalSpec(0.84f, 0.14f, 11f, 24f, 1.0f, 0.28f),
            FloatingPetalSpec(0.12f, 0.28f, 9f, -18f, 0.85f, 0.22f),
            FloatingPetalSpec(0.76f, 0.42f, 10f, 40f, 1.15f, 0.24f),
            FloatingPetalSpec(0.22f, 0.62f, 12f, -35f, 0.9f, 0.26f),
            FloatingPetalSpec(0.88f, 0.72f, 9f, 15f, 1.05f, 0.20f),
            FloatingPetalSpec(0.08f, 0.84f, 11f, 52f, 0.8f, 0.25f)
        )
    }

    val backgroundBrush = if (isLight) {
        Brush.verticalGradient(
            colors = listOf(
                LavenderCanvasTop,
                LavenderCanvas,
                LavenderMist
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                bgColor,
                MaterialTheme.colorScheme.surface,
                bgColor
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft ambient glow orbs
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isLight) LavenderGlowSoft.copy(alpha = 0.45f) else primary.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.18f, size.height * 0.14f),
                    radius = size.maxDimension * 0.48f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isLight) secondary.copy(alpha = 0.16f) else secondary.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.86f, size.height * 0.56f),
                    radius = size.maxDimension * 0.46f
                )
            )

            if (showPetals) {
                val effectiveProgress = if (animationsEnabled) driftProgress else 0.15f
                val petalColor = if (isLight) secondary else primary
                petals.forEach { petal ->
                    val yOffset = ((petal.yFraction + effectiveProgress * petal.driftSpeed * 0.22f) % 1.0f) * size.height
                    val swayX = sin(effectiveProgress * 2.0 * PI + petal.xFraction * 6.0).toFloat() * 10.dp.toPx()
                    val cx = petal.xFraction * size.width + swayX
                    val angle = petal.baseRotation + sin(effectiveProgress * 2.0 * PI).toFloat() * 14f

                    rotate(degrees = angle, pivot = Offset(cx, yOffset)) {
                        val r = petal.radiusPx * (density / 2.5f).coerceIn(0.8f, 1.6f)
                        val path = Path().apply {
                            moveTo(cx, yOffset - r)
                            cubicTo(
                                cx + r * 0.85f, yOffset - r * 0.35f,
                                cx + r * 0.75f, yOffset + r * 0.65f,
                                cx, yOffset + r
                            )
                            cubicTo(
                                cx - r * 0.75f, yOffset + r * 0.65f,
                                cx - r * 0.85f, yOffset - r * 0.35f,
                                cx, yOffset - r
                            )
                            close()
                        }
                        drawPath(path = path, color = petalColor.copy(alpha = petal.alpha))
                    }
                }
            }
        }

        content()
    }
}

/**
 * Cute orbiting floating hearts & sparkles around Mikasa's avatar in Voice Chat.
 */
@Composable
fun FloatingHeartsAura(
    animationsEnabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "floating_hearts_aura")
    val bobPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hearts_bob"
    )

    val phase = if (animationsEnabled) bobPhase else 0.4f

    Canvas(modifier = modifier) {
        val hearts = listOf(
            Triple(Offset(size.width * 0.14f, size.height * 0.22f), 11.dp.toPx(), true),
            Triple(Offset(size.width * 0.86f, size.height * 0.18f), 13.dp.toPx(), false),
            Triple(Offset(size.width * 0.12f, size.height * 0.78f), 12.dp.toPx(), false),
            Triple(Offset(size.width * 0.88f, size.height * 0.80f), 11.dp.toPx(), true)
        )

        hearts.forEachIndexed { index, (baseCenter, heartSize, outlineOnly) ->
            val dy = sin((phase + index * 1.4f).toDouble()).toFloat() * 6.dp.toPx()
            val dx = cos((phase + index * 1.1f).toDouble()).toFloat() * 3.dp.toPx()
            val c = Offset(baseCenter.x + dx, baseCenter.y + dy)
            val s = heartSize

            val heartPath = Path().apply {
                moveTo(c.x, c.y + s * 0.42f)
                cubicTo(
                    c.x - s * 0.95f, c.y - s * 0.05f,
                    c.x - s * 0.55f, c.y - s * 0.78f,
                    c.x, c.y - s * 0.25f
                )
                cubicTo(
                    c.x + s * 0.55f, c.y - s * 0.78f,
                    c.x + s * 0.95f, c.y - s * 0.05f,
                    c.x, c.y + s * 0.42f
                )
                close()
            }

            if (outlineOnly) {
                drawPath(
                    path = heartPath,
                    color = tint.copy(alpha = 0.78f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
                )
            } else {
                drawPath(
                    path = heartPath,
                    color = tint.copy(alpha = 0.72f)
                )
            }
        }
    }
}

/**
 * Clean circular white/glass icon button matching the reference header & voice action buttons.
 */
@Composable
fun GlassCircleIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String? = null
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = 4.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .shadow(6.dp, CircleShape, ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
