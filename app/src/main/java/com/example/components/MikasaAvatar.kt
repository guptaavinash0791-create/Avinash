package com.example.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.managers.MikasaAnimationController
import com.example.managers.MikasaAvatarAnimState
import com.example.types.AssistantStatus
import com.example.types.WakeMicState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose

/**
 * Modular anime avatar component for Mikasa AI.
 * Stays calm when idle, and animates cleanly with awake spring, eye sparkle, and
 * luminous aura rings during wake trigger, command listening, thinking, speaking,
 * camera vision, success, and error states.
 */
@Composable
fun MikasaAvatar(
    status: AssistantStatus,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    animationsEnabled: Boolean = true,
    showStatusDot: Boolean = false,
    wakeMicState: WakeMicState = WakeMicState.IDLE,
    isCameraActive: Boolean = false,
    isSuccess: Boolean = false,
    hasError: Boolean = false
) {
    val controller = remember { MikasaAnimationController() }
    val visualSpec = remember(status, wakeMicState, animationsEnabled, isCameraActive, isSuccess, hasError) {
        controller.computeVisualSpec(
            status = status,
            wakeMicState = wakeMicState,
            animationsEnabled = animationsEnabled,
            isCameraActive = isCameraActive,
            isSuccess = isSuccess,
            hasError = hasError
        )
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val activePulse = remember { Animatable(1f) }
    val shouldRunPulse = animationsEnabled && visualSpec.shouldAnimatePulse
    LaunchedEffect(shouldRunPulse, visualSpec.targetScale) {
        if (shouldRunPulse) {
            activePulse.snapTo(1f)
            activePulse.animateTo(
                targetValue = visualSpec.targetScale,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                )
            )
        } else {
            activePulse.snapTo(1f)
        }
    }

    val haloRotation = remember { Animatable(0f) }
    val shouldRunRotation = animationsEnabled && visualSpec.shouldAnimateHaloRotation
    LaunchedEffect(shouldRunRotation) {
        if (shouldRunRotation) {
            haloRotation.snapTo(0f)
            haloRotation.animateTo(
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 4800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        } else {
            haloRotation.snapTo(0f)
        }
    }

    val springScale by animateFloatAsState(
        targetValue = if (visualSpec.animState == MikasaAvatarAnimState.AWAKE_TRIGGERED) 1.09f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "awake_spring_scale"
    )

    val ringBrush = when (visualSpec.animState) {
        MikasaAvatarAnimState.AWAKE_TRIGGERED -> Brush.sweepGradient(listOf(Color(0xFFFFD54F), primary, secondary, Color(0xFFFFD54F)))
        MikasaAvatarAnimState.THINKING -> Brush.sweepGradient(listOf(primary, secondary, Color.White, primary))
        MikasaAvatarAnimState.COMMAND_LISTENING -> Brush.sweepGradient(listOf(primary, secondary, Color(0xFFB79CFF), primary))
        MikasaAvatarAnimState.SPEAKING -> Brush.sweepGradient(listOf(tertiary, primary, secondary, tertiary))
        MikasaAvatarAnimState.CAMERA_ACTIVE -> Brush.sweepGradient(listOf(Color(0xFF26C6DA), primary, secondary, Color(0xFF26C6DA)))
        MikasaAvatarAnimState.SUCCESS -> Brush.linearGradient(listOf(StatusEmerald, primary))
        MikasaAvatarAnimState.ERROR -> Brush.linearGradient(listOf(StatusRose, StatusAmber))
        MikasaAvatarAnimState.PASSIVE_WAKE_LISTENING -> Brush.linearGradient(listOf(StatusEmerald.copy(alpha = 0.7f), primary))
        MikasaAvatarAnimState.CALM_IDLE -> if (status == AssistantStatus.API_KEY_MISSING) {
            Brush.linearGradient(listOf(StatusAmber, primary))
        } else {
            Brush.linearGradient(listOf(secondary.copy(alpha = 0.85f), primary))
        }
    }

    val effectiveScale = when {
        !animationsEnabled -> 1f
        visualSpec.shouldAnimatePulse -> maxOf(activePulse.value, springScale)
        else -> 1f
    }
    val effectiveRotation = if (animationsEnabled && visualSpec.shouldAnimateHaloRotation) haloRotation.value else 0f
    val ringStroke = (size * 0.045f).coerceIn(2.dp, 4.5.dp)

    Box(
        modifier = modifier
            .size(size)
            .testTag("mikasa_avatar"),
        contentAlignment = Alignment.Center
    ) {
        // Outer luminous pastel purple ring
        Box(
            modifier = Modifier
                .fillMaxSize()
                .scale(effectiveScale)
                .rotate(effectiveRotation)
                .shadow(
                    elevation = if (size >= 90.dp || visualSpec.showWakeAura) 12.dp else 4.dp,
                    shape = CircleShape,
                    ambientColor = primary.copy(alpha = 0.25f),
                    spotColor = primary.copy(alpha = 0.25f)
                )
                .clip(CircleShape)
                .background(ringBrush)
                .padding(ringStroke)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding((ringStroke * 0.55f).coerceAtLeast(1.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_mikasa_avatar),
                    contentDescription = stringResource(id = R.string.cd_mikasa_avatar),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }

        // Eye/face sparkle overlay when awake or actively listening
        AnimatedVisibility(
            visible = visualSpec.showEyeSparkle,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.5f),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.6f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 2.dp, y = (-2).dp)
                .testTag("mikasa_awake_sparkle")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Mikasa awake sparkle",
                tint = Color(0xFFFFD54F),
                modifier = Modifier
                    .size((size * 0.34f).coerceIn(14.dp, 26.dp))
                    .alpha(0.95f)
            )
        }

        if (showStatusDot) {
            val dotColor = when {
                visualSpec.animState == MikasaAvatarAnimState.AWAKE_TRIGGERED -> Color(0xFFFFD54F)
                status == AssistantStatus.ONLINE -> StatusEmerald
                status == AssistantStatus.LISTENING -> secondary
                status == AssistantStatus.THINKING -> primary
                status == AssistantStatus.SPEAKING -> tertiary
                status == AssistantStatus.API_KEY_MISSING -> StatusAmber
                else -> StatusEmerald
            }
            val dotSize = (size * 0.24f).coerceIn(10.dp, 18.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}
