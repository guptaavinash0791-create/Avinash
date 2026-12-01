package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.components.VoiceModeOverlay
import com.example.screens.ChatScreen
import com.example.screens.MikasaDashboardScreen
import com.example.types.AppSettings
import com.example.types.AssistantStatus
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.ui.theme.MikasaAITheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MikasaPastelUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `home dashboard renders pastel greeting input and 4 feature cards`() {
        var openedVoice = false
        var openedChat = false

        composeTestRule.setContent {
            MikasaAITheme(darkTheme = false) {
                MikasaDashboardScreen(
                    settings = AppSettings(
                        preferredUserName = "Avinash",
                        animationsEnabled = false
                    ),
                    geminiDiagnostics = GeminiConnectionDiagnostics(
                        status = GeminiConnectionStatus.CONNECTED
                    ),
                    status = AssistantStatus.ONLINE,
                    voiceRuntimeState = VoiceRuntimeState(),
                    inputText = "",
                    suggestions = emptyList(),
                    isAccessibilityEnabled = false,
                    onInputTextChange = {},
                    onSendAndOpenChat = {},
                    onQuickPromptAndOpenChat = {},
                    onOpenChat = { openedChat = true },
                    onOpenVoiceChat = { openedVoice = true },
                    onStartVoiceAndOpenVoiceChat = { openedVoice = true },
                    onOpenSettings = {},
                    onOpenMemory = {},
                    onOpenPermissions = {},
                    onOpenStudyMode = {},
                    onOpenCodingMode = {},
                    onOpenRoutines = {},
                    onOpenCustomCommands = {},
                    onOpenPermissionSettings = {},
                    onConfirmAction = {},
                    onCancelAction = {},
                    onRefreshPermissions = {},
                    onShowToast = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("home_greeting").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hey, Avinash 👋").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feature_voice_control").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feature_app_control").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feature_screen_touch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feature_smart_suggestion").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_chat").performClick()
        assertTrue(openedChat)
    }

    @Test
    fun `voice chat overlay renders listening state and chat switch`() {
        var switchedToChat = false

        composeTestRule.setContent {
            MikasaAITheme(darkTheme = false) {
                VoiceModeOverlay(
                    visible = true,
                    assistantName = "Mikasa AI",
                    runtimeState = VoiceRuntimeState(sessionState = VoiceSessionState.LISTENING),
                    handsFreeMode = false,
                    animationsEnabled = false,
                    lastAssistantReply = "",
                    onMicTap = {},
                    onStopListening = {},
                    onStopSpeaking = {},
                    onPauseSpeaking = {},
                    onResumeSpeaking = {},
                    onRepeatLast = {},
                    onClearConversation = {},
                    onOpenVoiceSettings = {},
                    onOpenChat = { switchedToChat = true },
                    onClose = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("voice_mode_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Voice Chat").assertIsDisplayed()
        composeTestRule.onNodeWithText("I'm Listening You...").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_open_chat_button").performClick()
        assertTrue(switchedToChat)
    }

    @Test
    fun `smart chat renders message cards and plus input bar`() {
        composeTestRule.setContent {
            MikasaAITheme(darkTheme = false) {
                ChatScreen(
                    messages = listOf(
                        Message(
                            id = "u1",
                            role = MessageRole.USER,
                            content = "Can you explain quantum computing in simple terms?"
                        ),
                        Message(
                            id = "a1",
                            role = MessageRole.ASSISTANT,
                            content = "Quantum computing uses qubits that can exist in multiple states simultaneously."
                        )
                    ),
                    settings = AppSettings(animationsEnabled = false),
                    geminiDiagnostics = GeminiConnectionDiagnostics(
                        status = GeminiConnectionStatus.CONNECTED
                    ),
                    status = AssistantStatus.ONLINE,
                    isStreaming = false,
                    isSpeaking = false,
                    voiceModeActive = false,
                    voiceRuntimeState = VoiceRuntimeState(),
                    inputText = "",
                    pendingAttachmentUri = null,
                    suggestions = emptyList(),
                    onBack = {},
                    onInputTextChange = {},
                    onSendClick = {},
                    onStopClick = {},
                    onSuggestionClick = {},
                    onRegenerate = {},
                    onClearConversation = {},
                    onSpeakMessage = {},
                    onStopSpeaking = {},
                    onToggleVoiceMode = {},
                    onStartInAppVoiceInput = {},
                    onStopVoiceListening = {},
                    onShowToast = {},
                    onOpenSettings = {},
                    onOpenMemory = {},
                    onRefreshPermissions = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("smart_chat_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_messages_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_plus_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed()
    }
}
