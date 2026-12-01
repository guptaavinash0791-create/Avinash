package com.example.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.components.MikasaAvatar
import com.example.components.PastelLavenderBackdrop
import com.example.domain.commands.PendingActionConfirmation
import com.example.managers.MikasaAnimationController
import com.example.managers.MikasaAvatarAnimState
import com.example.types.AppSettings
import com.example.types.AssistantStatus
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.types.WakeMicState
import com.example.ui.theme.CaveatFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.utils.SmartSuggestion

private enum class HomeSheetType {
    APP_CONTROL,
    SCREEN_TOUCH,
    SMART_SUGGESTIONS,
    TOOLS_HUB
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikasaDashboardScreen(
    settings: AppSettings,
    geminiDiagnostics: GeminiConnectionDiagnostics,
    status: AssistantStatus,
    voiceRuntimeState: VoiceRuntimeState,
    inputText: String,
    suggestions: List<SmartSuggestion>,
    isAccessibilityEnabled: Boolean,
    pendingConfirmation: PendingActionConfirmation? = null,
    onInputTextChange: (String) -> Unit,
    onSendAndOpenChat: () -> Unit,
    onQuickPromptAndOpenChat: (String) -> Unit,
    onOpenChat: () -> Unit,
    onOpenVoiceChat: () -> Unit,
    onStartVoiceAndOpenVoiceChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenStudyMode: () -> Unit,
    onOpenCodingMode: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenCustomCommands: () -> Unit,
    onOpenSmartControl: () -> Unit = {},
    onOpenCameraVision: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    isCameraActive: Boolean = false,
    isAvatarSuccess: Boolean = false,
    hasAvatarError: Boolean = false,
    onOpenPermissionSettings: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onRefreshPermissions: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeSheet by remember { mutableStateOf<HomeSheetType?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions(!granted)
        if (granted) {
            onStartVoiceAndOpenVoiceChat()
        } else {
            onShowToast("Microphone permission allow karo to Mikasa voice chat use kar sake.")
        }
    }

    fun launchVoiceWithPermission() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartVoiceAndOpenVoiceChat()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val cleanUser = settings.preferredUserName.trim().ifBlank { "Avinash" }
    val animController = remember { MikasaAnimationController() }
    val avatarVisualSpec = remember(
        status,
        voiceRuntimeState.wakeMicState,
        settings.animationsEnabled,
        isCameraActive,
        isAvatarSuccess,
        hasAvatarError
    ) {
        animController.computeVisualSpec(
            status = status,
            wakeMicState = voiceRuntimeState.wakeMicState,
            animationsEnabled = settings.animationsEnabled,
            isCameraActive = isCameraActive,
            isSuccess = isAvatarSuccess,
            hasError = hasAvatarError
        )
    }

    val heroOffsetY by animateFloatAsState(
        targetValue = if (avatarVisualSpec.animState == MikasaAvatarAnimState.AWAKE_TRIGGERED && settings.animationsEnabled) -4f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "hero_awake_lift"
    )

    PastelLavenderBackdrop(
        animationsEnabled = settings.animationsEnabled && avatarVisualSpec.animState != MikasaAvatarAnimState.CALM_IDLE,
        showPetals = true,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        ) {
            // Scrollable Main Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                // Top Header: Circular Mikasa Avatar + "Mikasa AI" + Subtitle + Settings/Pro Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        MikasaAvatar(
                            status = status,
                            size = 52.dp,
                            animationsEnabled = settings.animationsEnabled,
                            showStatusDot = false,
                            wakeMicState = voiceRuntimeState.wakeMicState,
                            isCameraActive = isCameraActive,
                            isSuccess = isAvatarSuccess,
                            hasError = hasAvatarError
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = settings.assistantName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = stringResource(id = R.string.mikasa_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Purple Gradient Settings / Suite Pill Button
                    val pillBrush = Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.primary
                        )
                    )
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(50),
                        color = Color.Transparent,
                        shadowElevation = 4.dp,
                        modifier = Modifier.testTag("home_settings_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .background(pillBrush)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(id = R.string.cd_settings),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Compact Live System Status Bar
                MikasaSystemStatusBar(
                    settings = settings,
                    geminiDiagnostics = geminiDiagnostics,
                    voiceRuntimeState = voiceRuntimeState,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onOpenSettings = onOpenSettings,
                    onOpenAccessibility = { onOpenPermissionSettings("ACCESSIBILITY") },
                    onOpenMemory = onOpenMemory,
                    contentPadding = PaddingValues(horizontal = 0.dp)
                )

                // Live Wake & Voice State Pill on Home Screen
                AnimatedVisibility(visible = voiceRuntimeState.wakeMicState != WakeMicState.IDLE) {
                    val wakeBannerText = when (voiceRuntimeState.wakeMicState) {
                        WakeMicState.WAKE_WORD_LISTENING -> "Hey Mikasa ready • listening calmly"
                        WakeMicState.WAKE_WORD_DETECTED -> "Hey Mikasa! Haan $cleanUser, bolo…"
                        WakeMicState.COMMAND_LISTENING -> "Listening for your command…"
                        WakeMicState.PROCESSING -> "Mikasa is thinking…"
                        WakeMicState.SPEAKING -> "Mikasa is speaking…"
                        WakeMicState.IDLE -> ""
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (voiceRuntimeState.wakeMicState == WakeMicState.WAKE_WORD_LISTENING) {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (voiceRuntimeState.wakeMicState == WakeMicState.WAKE_WORD_LISTENING) {
                                StatusEmerald.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_wake_state_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (voiceRuntimeState.wakeMicState == WakeMicState.WAKE_WORD_LISTENING) {
                                    StatusEmerald
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = wakeBannerText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Non-intrusive Gemini Setup Notice
                AnimatedVisibility(
                    visible = geminiDiagnostics.status != GeminiConnectionStatus.CONNECTED &&
                        geminiDiagnostics.status != GeminiConnectionStatus.VALIDATING
                ) {
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = geminiDiagnostics.statusMessage.ifBlank {
                                    "Gemini API key verify karne ke liye Settings open karo."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Setup",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Greeting Block
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hey, $cleanUser 👋",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                        modifier = Modifier.testTag("home_greeting")
                    )
                    Text(
                        text = "How can I help you\ntoday?",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 27.sp,
                            lineHeight = 32.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Large Rounded Pill Input Card ("Ask me anything...")
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 10.dp,
                            shape = RoundedCornerShape(32.dp),
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val micBrush = Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.secondary,
                                MaterialTheme.colorScheme.primary
                            )
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(micBrush)
                                .testTag("home_mic_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = { launchVoiceWithPermission() },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(id = R.string.cd_start_voice),
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        TextField(
                            value = inputText,
                            onValueChange = onInputTextChange,
                            placeholder = {
                                Text(
                                    text = stringResource(id = R.string.input_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputText.isNotBlank()) onSendAndOpenChat() else onOpenChat()
                                }
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_input_field")
                        )

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(micBrush)
                                .testTag("home_send_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = {
                                    if (inputText.isNotBlank()) onSendAndOpenChat() else onOpenChat()
                                },
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = stringResource(id = R.string.cd_send_message),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 2x2 Feature Cards Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardFeatureCard(
                            title = "Voice Control",
                            subtitle = "Talk & get instant response",
                            icon = Icons.Rounded.GraphicEq,
                            onClick = { launchVoiceWithPermission() },
                            testTag = "feature_voice_control",
                            modifier = Modifier.weight(1f)
                        )
                        DashboardFeatureCard(
                            title = "App Control",
                            subtitle = "Open any app with voice",
                            icon = Icons.Rounded.GridView,
                            onClick = { activeSheet = HomeSheetType.APP_CONTROL },
                            testTag = "feature_app_control",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardFeatureCard(
                            title = "Screen Touch",
                            subtitle = "Tap & swipe with voice",
                            icon = Icons.Rounded.TouchApp,
                            onClick = { activeSheet = HomeSheetType.SCREEN_TOUCH },
                            testTag = "feature_screen_touch",
                            modifier = Modifier.weight(1f)
                        )
                        DashboardFeatureCard(
                            title = "Smart Suggestion",
                            subtitle = "Get helpful tips & ideas",
                            icon = Icons.Rounded.Lightbulb,
                            onClick = { activeSheet = HomeSheetType.SMART_SUGGESTIONS },
                            testTag = "feature_smart_suggestion",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Larger Mikasa Hero Artwork + Handwritten "Mikasa ♡" Signature
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(174.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mikasa_hero),
                        contentDescription = stringResource(id = R.string.cd_mikasa_avatar),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .height(174.dp)
                            .widthIn(max = 260.dp)
                            .offset(y = heroOffsetY.dp)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 18.dp, top = 12.dp)
                    ) {
                        Text(
                            text = "Mikasa",
                            fontFamily = CaveatFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 30.sp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
                        )
                        Text(
                            text = "A ♡",
                            fontFamily = CaveatFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Bottom Pastel Navigation Bar with Elevated Center Voice Button
            MikasaBottomNavBar(
                onHomeClick = {},
                onChatClick = onOpenChat,
                onVoiceClick = { launchVoiceWithPermission() },
                onToolsClick = { activeSheet = HomeSheetType.TOOLS_HUB },
                onMoreClick = onOpenSettings
            )
        }
    }

    // Feature & Tools Bottom Sheets
    if (activeSheet != null) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            when (activeSheet) {
                HomeSheetType.APP_CONTROL -> {
                    AppControlSheetContent(
                        phoneControlEnabled = settings.phoneAppControlEnabled,
                        onRunPrompt = { prompt ->
                            activeSheet = null
                            onQuickPromptAndOpenChat(prompt)
                        },
                        onOpenSmartControl = {
                            activeSheet = null
                            onOpenSmartControl()
                        },
                        onOpenCustomCommands = {
                            activeSheet = null
                            onOpenCustomCommands()
                        },
                        onOpenSettings = {
                            activeSheet = null
                            onOpenSettings()
                        }
                    )
                }
                HomeSheetType.SCREEN_TOUCH -> {
                    ScreenTouchSheetContent(
                        isAccessibilityEnabled = isAccessibilityEnabled,
                        onOpenAccessibilitySettings = {
                            activeSheet = null
                            onOpenPermissionSettings("ACCESSIBILITY")
                        },
                        onRunTouchCommand = { cmd ->
                            activeSheet = null
                            onQuickPromptAndOpenChat(cmd)
                        }
                    )
                }
                HomeSheetType.SMART_SUGGESTIONS -> {
                    SmartSuggestionsSheetContent(
                        suggestions = suggestions,
                        onSelectPrompt = { prompt ->
                            activeSheet = null
                            onQuickPromptAndOpenChat(prompt)
                        },
                        onOpenStudyMode = {
                            activeSheet = null
                            onOpenStudyMode()
                        },
                        onOpenCodingMode = {
                            activeSheet = null
                            onOpenCodingMode()
                        }
                    )
                }
                HomeSheetType.TOOLS_HUB -> {
                    ToolsHubSheetContent(
                        onOpenCameraVision = {
                            activeSheet = null
                            onOpenCameraVision()
                        },
                        onOpenDiagnostics = {
                            activeSheet = null
                            onOpenDiagnostics()
                        },
                        onOpenSmartControl = {
                            activeSheet = null
                            onOpenSmartControl()
                        },
                        onOpenStudyMode = {
                            activeSheet = null
                            onOpenStudyMode()
                        },
                        onOpenCodingMode = {
                            activeSheet = null
                            onOpenCodingMode()
                        },
                        onOpenRoutines = {
                            activeSheet = null
                            onOpenRoutines()
                        },
                        onOpenCustomCommands = {
                            activeSheet = null
                            onOpenCustomCommands()
                        },
                        onOpenMemory = {
                            activeSheet = null
                            onOpenMemory()
                        },
                        onOpenPermissions = {
                            activeSheet = null
                            onOpenPermissions()
                        }
                    )
                }
                null -> Unit
            }
        }
    }

    if (pendingConfirmation != null) {
        AlertDialog(
            onDismissRequest = onCancelAction,
            title = { Text(pendingConfirmation.title) },
            text = { Text(pendingConfirmation.promptMessage) },
            confirmButton = {
                Button(
                    onClick = onConfirmAction,
                    modifier = Modifier.testTag("confirm_action_button")
                ) {
                    Text(pendingConfirmation.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelAction,
                    modifier = Modifier.testTag("cancel_action_button")
                ) {
                    Text(pendingConfirmation.cancelLabel)
                }
            }
        )
    }
}

@Composable
private fun DashboardFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed) 0.97f else 1f

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 3.dp,
        modifier = modifier
            .scale(scale)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MikasaBottomNavBar(
    onHomeClick: () -> Unit,
    onChatClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onToolsClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val primaryBrush = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.primary
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BottomNavItem(
                    label = "Home",
                    icon = Icons.Rounded.Home,
                    selected = true,
                    onClick = onHomeClick,
                    testTag = "nav_home"
                )
                BottomNavItem(
                    label = "Chat",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    selected = false,
                    onClick = onChatClick,
                    testTag = "nav_chat"
                )

                // Spacer for centered elevated Voice Mic button
                Spacer(modifier = Modifier.width(64.dp))

                BottomNavItem(
                    label = "Tools",
                    icon = Icons.Rounded.ViewInAr,
                    selected = false,
                    onClick = onToolsClick,
                    testTag = "nav_tools"
                )
                BottomNavItem(
                    label = "More",
                    icon = Icons.Rounded.MoreHoriz,
                    selected = false,
                    onClick = onMoreClick,
                    testTag = "nav_more"
                )
            }
        }

        // Elevated Center Glowing Voice/Mic Button
        Box(
            modifier = Modifier
                .padding(bottom = 12.dp)
                .size(62.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = CircleShape,
                    ambientColor = MaterialTheme.colorScheme.primary,
                    spotColor = MaterialTheme.colorScheme.primary
                )
                .clip(CircleShape)
                .background(primaryBrush)
                .border(3.dp, Color.White, CircleShape)
                .testTag("nav_center_mic"),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onVoiceClick,
                modifier = Modifier.size(62.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(id = R.string.cd_voice_mode),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.primary
                                )
                            )
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppControlSheetContent(
    phoneControlEnabled: Boolean,
    onRunPrompt: (String) -> Unit,
    onOpenSmartControl: () -> Unit,
    onOpenCustomCommands: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "App & Phone Controls",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (phoneControlEnabled) {
                "Tap any quick action or speak naturally to Mikasa."
            } else {
                "Phone & App Control abhi Settings me disabled hai."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!phoneControlEnabled) {
            OutlinedButton(onClick = onOpenSettings, shape = RoundedCornerShape(14.dp)) {
                Text("Enable in Settings")
            }
        }
        SheetActionRow("Smart Smartphone Control", "Apps, Flashlight, Volume, Brightness, Storage & Info", Icons.Rounded.Tune) {
            onOpenSmartControl()
        }
        SheetActionRow("Open YouTube", "Launch YouTube app", Icons.Rounded.PlayCircleOutline) {
            onRunPrompt("Open YouTube")
        }
        SheetActionRow("Flashlight On", "Toggle camera torch", Icons.Rounded.FlashlightOn) {
            onRunPrompt("Flashlight on karo")
        }
        SheetActionRow("Battery & Device Info", "Check battery & status", Icons.Rounded.BatteryChargingFull) {
            onRunPrompt("Battery kitni hai?")
        }
        SheetActionRow("Wi-Fi & Network", "Check internet status", Icons.Rounded.Wifi) {
            onRunPrompt("WiFi connected hai kya?")
        }
        SheetActionRow("Custom Commands", "Create your own voice triggers", Icons.Rounded.Bolt) {
            onOpenCustomCommands()
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun ScreenTouchSheetContent(
    isAccessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRunTouchCommand: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Screen Touch & Swipe",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = null,
                        tint = if (isAccessibilityEnabled) StatusEmerald else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (isAccessibilityEnabled) "Accessibility Active" else "Setup Required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isAccessibilityEnabled) {
                                "Tap, Swipe, Back, Home & Scroll ready."
                            } else {
                                "Enable Mikasa Accessibility in Android Settings for screen touch."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isAccessibilityEnabled) {
                    Button(onClick = onOpenAccessibilitySettings, shape = RoundedCornerShape(12.dp)) {
                        Text("Enable")
                    }
                }
            }
        }
        SheetActionRow("Swipe Down", "\"Screen par neeche swipe karo\"", Icons.Rounded.TouchApp) {
            onRunTouchCommand("Screen par neeche swipe karo")
        }
        SheetActionRow("Go Back", "\"Go back\"", Icons.Rounded.TouchApp) {
            onRunTouchCommand("Go back")
        }
        SheetActionRow("Read Screen", "\"Screen par kya likha hai?\"", Icons.Rounded.AccessibilityNew) {
            onRunTouchCommand("Screen par kya likha hai?")
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SmartSuggestionsSheetContent(
    suggestions: List<SmartSuggestion>,
    onSelectPrompt: (String) -> Unit,
    onOpenStudyMode: () -> Unit,
    onOpenCodingMode: () -> Unit
) {
    val starters = remember(suggestions) {
        val base = suggestions.map { it.label to it.promptTemplate }
        if (base.isNotEmpty()) base else listOf(
            "Productive Day Plan" to "Hey Mikasa! Aaj ka din productive kaise banayein?",
            "Explain in Hinglish" to "Kotlin coroutines ko simple Hinglish me samjhao",
            "Evening Study Plan" to "Mere liye ek 2-hour evening study plan bana do"
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Smart Suggestions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        starters.take(4).forEach { (title, prompt) ->
            SheetActionRow(title, prompt, Icons.Rounded.AutoAwesome) {
                onSelectPrompt(prompt)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenStudyMode,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Study Mode")
            }
            OutlinedButton(
                onClick = onOpenCodingMode,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Coding Mode")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun ToolsHubSheetContent(
    onOpenCameraVision: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSmartControl: () -> Unit,
    onOpenStudyMode: () -> Unit,
    onOpenCodingMode: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenCustomCommands: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Mikasa Tools",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        SheetActionRow("Camera Vision (Live Look)", "Live camera preview, capture & AI visual Q&A", Icons.Rounded.Videocam, onOpenCameraVision)
        SheetActionRow("System Diagnostics", "13-subsystem self-test (API, Mic, Camera, Voice, Permissions)", Icons.Rounded.HealthAndSafety, onOpenDiagnostics)
        SheetActionRow("Smart Smartphone Control", "Apps, Screen Automation, Flashlight, Volume & Device Info", Icons.Rounded.Tune, onOpenSmartControl)
        SheetActionRow("Study Mode", "Focus timer, notes, flashcards & quizzes", Icons.AutoMirrored.Rounded.MenuBook, onOpenStudyMode)
        SheetActionRow("Coding Mode", "Debug, refactor & explain code", Icons.Rounded.Code, onOpenCodingMode)
        SheetActionRow("Routines & Reminders", "Daily schedules & reminders", Icons.Rounded.EventRepeat, onOpenRoutines)
        SheetActionRow("Custom Commands", "Personal voice trigger phrases", Icons.Rounded.Bolt, onOpenCustomCommands)
        SheetActionRow("Memory Center", "Manage remembered context", Icons.Rounded.Memory, onOpenMemory)
        SheetActionRow("Phone Permissions", "Microphone, Camera, Accessibility & Device access", Icons.Rounded.Settings, onOpenPermissions)
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SheetActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
