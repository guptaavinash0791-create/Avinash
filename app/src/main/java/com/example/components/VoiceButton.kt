package com.example.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.types.VoiceSessionState

@Composable
fun VoiceButton(
    isListening: Boolean,
    sessionState: VoiceSessionState = if (isListening) VoiceSessionState.LISTENING else VoiceSessionState.IDLE,
    animationsEnabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseScale = remember { Animatable(1f) }
    val shouldPulse = animationsEnabled && sessionState == VoiceSessionState.LISTENING
    LaunchedEffect(shouldPulse) {
        if (shouldPulse) {
            pulseScale.animateTo(
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse)
            )
        } else {
            pulseScale.snapTo(1f)
        }
    }

    val containerColor by animateColorAsState(
        targetValue = when (sessionState) {
            VoiceSessionState.LISTENING, VoiceSessionState.INTERRUPTED ->
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
            VoiceSessionState.SPEAKING -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
            VoiceSessionState.THINKING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
            VoiceSessionState.PAUSED, VoiceSessionState.ERROR, VoiceSessionState.IDLE ->
                MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "mic_bg"
    )
    val tintColor by animateColorAsState(
        targetValue = when (sessionState) {
            VoiceSessionState.LISTENING, VoiceSessionState.INTERRUPTED ->
                MaterialTheme.colorScheme.secondary
            VoiceSessionState.SPEAKING -> MaterialTheme.colorScheme.tertiary
            VoiceSessionState.THINKING -> MaterialTheme.colorScheme.primary
            VoiceSessionState.PAUSED, VoiceSessionState.ERROR, VoiceSessionState.IDLE ->
                MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "mic_tint"
    )

    val icon = when (sessionState) {
        VoiceSessionState.SPEAKING -> Icons.Rounded.GraphicEq
        VoiceSessionState.THINKING -> Icons.Rounded.AutoAwesome
        else -> Icons.Rounded.Mic
    }

    val contentDesc = when (sessionState) {
        VoiceSessionState.LISTENING -> stringResource(id = R.string.cd_stop_voice)
        VoiceSessionState.SPEAKING, VoiceSessionState.THINKING -> stringResource(id = R.string.cd_interrupt_speak)
        else -> stringResource(id = R.string.cd_start_voice)
    }

    IconButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .scale(pulseScale.value)
            .clip(CircleShape)
            .background(containerColor)
            .testTag("mic_button")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = tintColor,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
fun VoiceModeButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBrush = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary
        )
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .then(
                if (isActive) {
                    Modifier.background(activeBrush)
                } else {
                    Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            CircleShape
                        )
                }
            )
            .testTag("voice_mode_button"),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Rounded.RecordVoiceOver,
                contentDescription = stringResource(id = R.string.cd_voice_mode),
                tint = if (isActive) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
