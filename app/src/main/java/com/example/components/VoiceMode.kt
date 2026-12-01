package com.example.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.types.AssistantStatus
import com.example.types.GeminiLiveStatus
import com.example.types.MicPermissionState
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState

@Composable
fun VoiceModeOverlay(
    visible: Boolean,
    assistantName: String,
    runtimeState: VoiceRuntimeState,
    handsFreeMode: Boolean,
    animationsEnabled: Boolean,
    lastAssistantReply: String,
    geminiLiveEnabled: Boolean = false,
    onToggleGeminiLive: (Boolean) -> Unit = {},
    onMicTap: () -> Unit,
    onStopListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onPauseSpeaking: () -> Unit,
    onResumeSpeaking: () -> Unit,
    onRepeatLast: () -> Unit,
    onClearConversation: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenChat: () -> Unit = onClose@{},
    onInterruptAndListen: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        BackHandler(enabled = visible) {
            onClose()
        }

        val avatarStatus = when (runtimeState.sessionState) {
            VoiceSessionState.LISTENING, VoiceSessionState.INTERRUPTED -> AssistantStatus.LISTENING
            VoiceSessionState.THINKING -> AssistantStatus.THINKING
            VoiceSessionState.SPEAKING -> AssistantStatus.SPEAKING
            VoiceSessionState.ERROR -> AssistantStatus.API_KEY_MISSING
            VoiceSessionState.IDLE, VoiceSessionState.PAUSED -> AssistantStatus.ONLINE
        }

        val isMotionActive = visible && animationsEnabled && (
            runtimeState.sessionState == VoiceSessionState.LISTENING ||
                runtimeState.sessionState == VoiceSessionState.SPEAKING ||
                runtimeState.sessionState == VoiceSessionState.THINKING ||
                runtimeState.sessionState == VoiceSessionState.INTERRUPTED
            )

        val micPulse = remember { Animatable(1f) }
        val shouldPulseMic = visible && animationsEnabled && runtimeState.sessionState == VoiceSessionState.LISTENING
        LaunchedEffect(shouldPulseMic) {
            if (shouldPulseMic) {
                micPulse.animateTo(
                    targetValue = 1.09f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    )
                )
            } else {
                micPulse.snapTo(1f)
            }
        }

        val stateHeadline = when (runtimeState.sessionState) {
            VoiceSessionState.LISTENING -> "I'm Listening..."
            VoiceSessionState.INTERRUPTED -> "Listening to you..."
            VoiceSessionState.SPEAKING -> "Mikasa is Speaking..."
            VoiceSessionState.THINKING -> "Mikasa is Thinking..."
            VoiceSessionState.PAUSED -> "Voice Paused"
            VoiceSessionState.ERROR -> "Voice Unavailable"
            VoiceSessionState.IDLE -> "I'm Ready for You..."
        }

        PastelLavenderBackdrop(
            animationsEnabled = isMotionActive,
            showPetals = true,
            modifier = Modifier.testTag("voice_mode_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .align(Alignment.Center)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header: Back Button + "Voice Chat" + History/Settings Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GlassCircleIconButton(
                        onClick = onClose,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.cd_back),
                        testTag = "voice_mode_back_button"
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Voice Chat",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (handsFreeMode || geminiLiveEnabled) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (handsFreeMode) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.HeadsetMic,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Hands-Free",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                                if (geminiLiveEnabled) {
                                    Surface(
                                        onClick = { onToggleGeminiLive(false) },
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                        modifier = Modifier.testTag("voice_gemini_live_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = "Gemini Live Voice active",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = if (runtimeState.geminiLiveStatus != GeminiLiveStatus.IDLE) {
                                                    runtimeState.geminiLiveStatus.label
                                                } else {
                                                    "Gemini Live"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    GlassCircleIconButton(
                        onClick = onOpenVoiceSettings,
                        icon = Icons.Rounded.History,
                        contentDescription = stringResource(id = R.string.cd_open_voice_settings),
                        testTag = "voice_mode_settings_button"
                    )
                }

                // Center: Waveform + Status Headline + Concentric Avatar + Floating Hearts + Subtitle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    VoiceVisualizer(
                        sessionState = runtimeState.sessionState,
                        audioAmplitude = runtimeState.audioAmplitude,
                        animationsEnabled = animationsEnabled,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .height(44.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stateHeadline,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (runtimeState.sessionState) {
                            VoiceSessionState.ERROR -> MaterialTheme.colorScheme.error
                            VoiceSessionState.SPEAKING -> MaterialTheme.colorScheme.tertiary
                            VoiceSessionState.INTERRUPTED -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onBackground
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("voice_mode_state_label")
                    )

                    if (runtimeState.sessionState == VoiceSessionState.THINKING) {
                        Spacer(modifier = Modifier.height(6.dp))
                        ThinkingDotsIndicator(
                            visible = true,
                            animationsEnabled = animationsEnabled
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Audio-reactive Voice Orb + subtle aura + centered Mikasa avatar
                    Box(
                        modifier = Modifier.size(258.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        FloatingHeartsAura(
                            animationsEnabled = isMotionActive,
                            tint = when (runtimeState.sessionState) {
                                VoiceSessionState.SPEAKING -> MaterialTheme.colorScheme.tertiary
                                VoiceSessionState.LISTENING, VoiceSessionState.INTERRUPTED -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        MikasaReactiveVoiceOrb(
                            sessionState = runtimeState.sessionState,
                            audioAmplitude = runtimeState.audioAmplitude,
                            animationsEnabled = animationsEnabled,
                            bargeInEnabled = runtimeState.bargeInEnabled,
                            orbSize = 252.dp,
                            onOrbClick = {
                                when (runtimeState.sessionState) {
                                    VoiceSessionState.LISTENING -> onStopListening()
                                    VoiceSessionState.SPEAKING, VoiceSessionState.THINKING -> {
                                        if (runtimeState.bargeInEnabled) {
                                            (onInterruptAndListen ?: onMicTap).invoke()
                                        }
                                    }
                                    else -> onMicTap()
                                }
                            }
                        ) {
                            MikasaAvatar(
                                status = avatarStatus,
                                size = 166.dp,
                                animationsEnabled = animationsEnabled,
                                showStatusDot = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Live transcript / intro / reply text
                    val displayBannerText = when {
                        !runtimeState.errorMessage.isNullOrBlank() -> runtimeState.errorMessage
                        runtimeState.sessionState == VoiceSessionState.LISTENING &&
                            runtimeState.partialTranscript.isNotBlank() ->
                            "\"${runtimeState.partialTranscript}\""
                        lastAssistantReply.isNotBlank() -> lastAssistantReply
                        else -> "Hello 👋 I'm $assistantName, here to help you explore new things and tackle tricky questions"
                    }

                    Text(
                        text = displayBannerText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 330.dp)
                            .padding(horizontal = 8.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        val voiceTag = if (geminiLiveEnabled && runtimeState.geminiLiveStatus != GeminiLiveStatus.IDLE) {
                            runtimeState.geminiLiveStatus.label
                        } else {
                            runtimeState.selectedVoiceProfile.title
                        }
                        Text(
                            text = "Mic: ${runtimeState.micPermission.label} • Voice: $voiceTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (runtimeState.micPermission == MicPermissionState.DENIED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    if ((runtimeState.sessionState == VoiceSessionState.SPEAKING ||
                            runtimeState.sessionState == VoiceSessionState.THINKING) &&
                        runtimeState.bargeInEnabled
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap orb or mic anytime to interrupt",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }

                    if (!runtimeState.fallbackNotice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = runtimeState.fallbackNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    // Compact playback controls when speaking, paused, or reply exists
                    if (runtimeState.sessionState == VoiceSessionState.SPEAKING ||
                        runtimeState.canResumeSpeech ||
                        lastAssistantReply.isNotBlank()
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (lastAssistantReply.isNotBlank()) {
                                OutlinedButton(
                                    onClick = onRepeatLast,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("voice_repeat_button")
                                ) {
                                    Icon(Icons.Rounded.Replay, contentDescription = "Repeat last response", modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Repeat", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            when {
                                runtimeState.sessionState == VoiceSessionState.SPEAKING -> {
                                    Button(
                                        onClick = onPauseSpeaking,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("voice_pause_button")
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = "Pause speaking", modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pause", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = onStopSpeaking,
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("voice_stop_speaking_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = stringResource(id = R.string.cd_stop_speaking), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                runtimeState.canResumeSpeech -> {
                                    Button(
                                        onClick = onResumeSpeaking,
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("voice_resume_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume speaking", modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Resume", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = onStopSpeaking,
                                        shape = RoundedCornerShape(50),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("voice_stop_speaking_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = stringResource(id = R.string.cd_stop_speaking), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Row: Chat button + Large Glowing Mic Button + Close button
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        // Left: Switch to Smart Chat
                        GlassCircleIconButton(
                            onClick = onOpenChat,
                            icon = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = "Open Smart Chat",
                            size = 54.dp,
                            iconSize = 24.dp,
                            testTag = "voice_open_chat_button"
                        )

                        // Center: Large Glowing Microphone Button
                        val isListening = runtimeState.sessionState == VoiceSessionState.LISTENING
                        val primaryBrush = Brush.linearGradient(
                            if (isListening) {
                                listOf(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.tertiary)
                            } else {
                                listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)
                            }
                        )

                        Box(
                            modifier = Modifier.size(92.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            // Soft outer glow halo
                            Box(
                                modifier = Modifier
                                    .size(90.dp)
                                    .scale(micPulse.value)
                                    .clip(CircleShape)
                                    .background(
                                        (if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                            .copy(alpha = 0.18f)
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .shadow(
                                        elevation = 14.dp,
                                        shape = CircleShape,
                                        ambientColor = MaterialTheme.colorScheme.primary,
                                        spotColor = MaterialTheme.colorScheme.primary
                                    )
                                    .clip(CircleShape)
                                    .background(primaryBrush)
                                    .border(2.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                IconButton(
                                    onClick = {
                                        if (isListening) onStopListening() else onMicTap()
                                    },
                                    modifier = Modifier
                                        .size(72.dp)
                                        .testTag("voice_mode_primary_mic")
                                ) {
                                    Icon(
                                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                        contentDescription = stringResource(
                                            id = if (isListening) R.string.cd_stop_voice else R.string.cd_start_voice
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        // Right: Close Voice Chat
                        GlassCircleIconButton(
                            onClick = onClose,
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close voice mode",
                            size = 54.dp,
                            iconSize = 24.dp,
                            testTag = "voice_mode_close_button"
                        )
                    }

                    if (lastAssistantReply.isNotBlank()) {
                        TextButton(
                            onClick = onClearConversation,
                            modifier = Modifier.testTag("voice_clear_chat_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteSweep,
                                contentDescription = stringResource(id = R.string.cd_clear_chat),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear Chat", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
