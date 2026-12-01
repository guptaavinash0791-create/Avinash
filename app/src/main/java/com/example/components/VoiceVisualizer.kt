package com.example.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.types.VoiceSessionState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun isMotionActive(state: VoiceSessionState): Boolean {
    return state == VoiceSessionState.LISTENING ||
        state == VoiceSessionState.SPEAKING ||
        state == VoiceSessionState.THINKING ||
        state == VoiceSessionState.INTERRUPTED
}

/**
 * Sound-wave equalizer driven by real microphone RMS when listening and real TTS/Gemini Live
 * output cadence/amplitude when speaking. Pauses frame animation completely in IDLE/PAUSED/ERROR
 * to avoid unnecessary idle GPU/CPU drain.
 */
@Composable
fun VoiceVisualizer(
    sessionState: VoiceSessionState,
    audioAmplitude: Float,
    animationsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    val activeMotion = animationsEnabled && isMotionActive(sessionState)
    val targetAmp = when (sessionState) {
        VoiceSessionState.LISTENING, VoiceSessionState.SPEAKING -> audioAmplitude.coerceIn(0.06f, 1f)
        VoiceSessionState.INTERRUPTED -> 0.42f
        VoiceSessionState.THINKING -> 0.24f
        VoiceSessionState.IDLE, VoiceSessionState.PAUSED, VoiceSessionState.ERROR -> 0.06f
    }
    val smoothedAmp by animateFloatAsState(
        targetValue = targetAmp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "amp_smooth"
    )

    var phase by remember { mutableFloatStateOf(0.7f) }
    LaunchedEffect(activeMotion, sessionState) {
        if (!activeMotion) {
            return@LaunchedEffect
        }
        var lastNanos = 0L
        val radPerSec = when (sessionState) {
            VoiceSessionState.SPEAKING -> 5.4f
            VoiceSessionState.LISTENING -> 4.2f
            VoiceSessionState.INTERRUPTED -> 7.0f
            VoiceSessionState.THINKING -> 2.8f
            else -> 0f
        }
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dt * radPerSec) % (2f * PI.toFloat())
                }
                lastNanos = now
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("voice_visualizer")
    ) {
        val barCount = 19
        val spacing = size.width / (barCount * 2f)
        val barWidth = spacing.coerceIn(4.dp.toPx(), 10.dp.toPx())
        val totalWidth = barCount * barWidth + (barCount - 1) * spacing
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f

        val brush = when (sessionState) {
            VoiceSessionState.LISTENING -> Brush.verticalGradient(listOf(secondary, primary))
            VoiceSessionState.SPEAKING -> Brush.verticalGradient(listOf(tertiary, primary))
            VoiceSessionState.THINKING -> Brush.verticalGradient(listOf(primary, secondary))
            VoiceSessionState.INTERRUPTED -> Brush.verticalGradient(listOf(secondary, tertiary))
            VoiceSessionState.ERROR -> Brush.verticalGradient(
                listOf(errorColor, errorColor.copy(alpha = 0.6f))
            )
            VoiceSessionState.IDLE, VoiceSessionState.PAUSED -> Brush.verticalGradient(listOf(muted, muted))
        }

        for (i in 0 until barCount) {
            val centerFactor = 1f - (kotlin.math.abs(i - barCount / 2) / (barCount / 2f))
            val activePhase = if (activeMotion) phase else 0.7f
            val wave = ((sin(activePhase + i * 0.55f) + 1f) / 2f)

            val heightFraction = when (sessionState) {
                VoiceSessionState.LISTENING ->
                    (0.18f + (smoothedAmp * 0.80f * (0.42f + 0.58f * wave))) * (0.48f + 0.52f * centerFactor)
                VoiceSessionState.SPEAKING ->
                    (0.20f + (smoothedAmp * 0.76f * (0.45f + 0.55f * wave))) * (0.48f + 0.52f * centerFactor)
                VoiceSessionState.INTERRUPTED ->
                    (0.24f + 0.36f * wave) * (0.55f + 0.45f * centerFactor)
                VoiceSessionState.THINKING ->
                    (0.16f + 0.28f * wave) * (0.5f + 0.5f * centerFactor)
                VoiceSessionState.PAUSED, VoiceSessionState.IDLE, VoiceSessionState.ERROR -> 0.14f
            }.coerceIn(0.12f, 0.96f)

            val barHeight = size.height * heightFraction
            val x = startX + i * (barWidth + spacing)
            val topY = centerY - (barHeight / 2f)

            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, topY),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * ChatGPT-style audio-reactive voice orb framing Mikasa's avatar.
 * - IDLE / PAUSED / ERROR: calm static halo (zero continuous frame loop).
 * - LISTENING: soft breathing halo modulated by live microphone RMS.
 * - THINKING: subtle rotating orbital sweep arc that clears as soon as audio starts.
 * - SPEAKING: glowing multi-ring harmonic aura modulated by live PCM / TTS word cadence.
 * - INTERRUPTED: brief crisp transition ripple into listening.
 */
@Composable
fun MikasaReactiveVoiceOrb(
    sessionState: VoiceSessionState,
    audioAmplitude: Float,
    animationsEnabled: Boolean = true,
    bargeInEnabled: Boolean = true,
    orbSize: Dp = 258.dp,
    onOrbClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surface

    val activeMotion = animationsEnabled && isMotionActive(sessionState)
    val rawAmpTarget = when (sessionState) {
        VoiceSessionState.LISTENING, VoiceSessionState.SPEAKING -> audioAmplitude.coerceIn(0f, 1f)
        VoiceSessionState.INTERRUPTED -> 0.45f
        VoiceSessionState.THINKING -> 0.18f
        VoiceSessionState.IDLE, VoiceSessionState.PAUSED, VoiceSessionState.ERROR -> 0f
    }
    val smoothedAmp by animateFloatAsState(
        targetValue = rawAmpTarget,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "orb_amp"
    )

    val ringColor by animateColorAsState(
        targetValue = when (sessionState) {
            VoiceSessionState.LISTENING -> primary
            VoiceSessionState.SPEAKING -> tertiary
            VoiceSessionState.THINKING -> secondary
            VoiceSessionState.INTERRUPTED -> secondary
            VoiceSessionState.ERROR -> errorColor
            VoiceSessionState.IDLE, VoiceSessionState.PAUSED -> primary.copy(alpha = 0.55f)
        },
        animationSpec = tween(220),
        label = "orb_ring_color"
    )

    var phase by remember { mutableFloatStateOf(0f) }
    var orbitDegrees by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(activeMotion, sessionState) {
        if (!activeMotion) {
            return@LaunchedEffect
        }
        var lastNanos = 0L
        val waveSpeed = when (sessionState) {
            VoiceSessionState.SPEAKING -> 4.8f
            VoiceSessionState.LISTENING -> 3.2f
            VoiceSessionState.INTERRUPTED -> 7.2f
            VoiceSessionState.THINKING -> 2.4f
            else -> 0f
        }
        val orbitSpeed = when (sessionState) {
            VoiceSessionState.THINKING -> 125f
            VoiceSessionState.SPEAKING -> 48f
            VoiceSessionState.LISTENING -> 32f
            VoiceSessionState.INTERRUPTED -> 160f
            else -> 0f
        }
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dt * waveSpeed) % (2f * PI.toFloat())
                    orbitDegrees = (orbitDegrees + dt * orbitSpeed) % 360f
                }
                lastNanos = now
            }
        }
    }

    val breatheWave = if (activeMotion) (sin(phase) + 1f) * 0.5f else 0.2f
    val reactiveScale = when (sessionState) {
        VoiceSessionState.SPEAKING -> 1f + (0.04f + smoothedAmp * 0.14f) * (0.65f + 0.35f * breatheWave)
        VoiceSessionState.LISTENING -> 1f + (0.03f + smoothedAmp * 0.11f) * (0.6f + 0.4f * breatheWave)
        VoiceSessionState.INTERRUPTED -> 1.07f
        VoiceSessionState.THINKING -> 1f + 0.025f * breatheWave
        VoiceSessionState.IDLE, VoiceSessionState.PAUSED, VoiceSessionState.ERROR -> 1f
    }

    val orbDescription = when {
        sessionState == VoiceSessionState.SPEAKING && bargeInEnabled ->
            "Mikasa is speaking. Tap orb to interrupt and speak."
        sessionState == VoiceSessionState.THINKING && bargeInEnabled ->
            "Mikasa is thinking. Tap orb to interrupt and speak."
        sessionState == VoiceSessionState.LISTENING ->
            "Mikasa is listening. Tap orb to stop listening."
        else -> "Mikasa voice orb. Tap to start talking."
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .then(
                if (onOrbClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onOrbClick)
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = orbDescription }
            .testTag("voice_reactive_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Outer audio-reactive aura
            val outerRadius = (maxRadius * 0.88f * reactiveScale).coerceAtMost(maxRadius * 0.98f)
            val auraAlpha = when (sessionState) {
                VoiceSessionState.SPEAKING -> 0.16f + smoothedAmp * 0.24f
                VoiceSessionState.LISTENING -> 0.14f + smoothedAmp * 0.22f
                VoiceSessionState.INTERRUPTED -> 0.28f
                VoiceSessionState.THINKING -> 0.12f
                VoiceSessionState.ERROR -> 0.10f
                VoiceSessionState.IDLE, VoiceSessionState.PAUSED -> 0.08f
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = auraAlpha),
                        surfaceColor.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius
                ),
                radius = outerRadius,
                center = center
            )

            // Secondary harmonic ring during active speech or listening
            if (sessionState == VoiceSessionState.SPEAKING ||
                sessionState == VoiceSessionState.LISTENING ||
                sessionState == VoiceSessionState.INTERRUPTED
            ) {
                val harmonicRadius = (maxRadius * (0.79f + smoothedAmp * 0.12f)).coerceAtMost(maxRadius * 0.96f)
                drawCircle(
                    color = ringColor.copy(alpha = (0.22f + smoothedAmp * 0.40f).coerceIn(0.18f, 0.72f)),
                    radius = harmonicRadius,
                    center = center,
                    style = Stroke(width = (1.6f + smoothedAmp * 2.4f).dp.toPx())
                )
            }

            // Inner orbital arc (prominent during THINKING, subtle during SPEAKING/LISTENING, calm static ring in IDLE)
            val arcRadius = maxRadius * 0.75f
            if (sessionState == VoiceSessionState.THINKING ||
                sessionState == VoiceSessionState.SPEAKING ||
                sessionState == VoiceSessionState.LISTENING ||
                sessionState == VoiceSessionState.INTERRUPTED
            ) {
                val sweep = when (sessionState) {
                    VoiceSessionState.THINKING -> 120f
                    VoiceSessionState.INTERRUPTED -> 210f
                    else -> 80f + smoothedAmp * 110f
                }
                val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.85f),
                            tertiary.copy(alpha = 0.65f),
                            Color.Transparent
                        )
                    ),
                    startAngle = orbitDegrees,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondary.copy(alpha = 0.45f),
                    startAngle = orbitDegrees + 180f,
                    sweepAngle = sweep * 0.65f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            } else {
                drawCircle(
                    color = ringColor.copy(alpha = 0.24f),
                    radius = arcRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Soft glowing inner container behind Mikasa's avatar
        Box(
            modifier = Modifier
                .size(orbSize * 0.72f)
                .scale(if (activeMotion) (1f + smoothedAmp * 0.035f) else 1f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ringColor.copy(alpha = 0.14f),
                            surfaceColor.copy(alpha = 0.35f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = ringColor.copy(alpha = 0.25f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Subtle three-dot thinking indicator shown only while VoiceSessionState == THINKING,
 * clearing automatically as soon as speech audio begins.
 */
@Composable
fun ThinkingDotsIndicator(
    visible: Boolean,
    animationsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visible, animationsEnabled) {
        if (!animationsEnabled) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dt * 5.0f) % (2f * PI.toFloat())
                }
                lastNanos = now
            }
        }
    }

    val dotColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier.testTag("voice_thinking_dots"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val offsetPhase = phase - idx * 0.7f
            val scale = if (animationsEnabled) {
                0.78f + 0.36f * ((cos(offsetPhase) + 1f) * 0.5f)
            } else {
                1f
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.85f))
            )
        }
    }
}
