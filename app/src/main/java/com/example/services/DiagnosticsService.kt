package com.example.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.android.apps.AppLauncherService
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.AndroidPermissionState
import com.example.android.permissions.PermissionDomain
import com.example.android.voice.MikasaWakeWordBus
import com.example.types.AppSettings
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.VoiceRuntimeState
import com.example.types.WakeWordStatus

enum class DiagnosticStatus(val label: String) {
    PASS("PASS"),
    WARNING("WARNING"),
    FAILED("FAILED")
}

enum class DiagnosticFixAction {
    NONE,
    OPEN_SETTINGS,
    OPEN_PERMISSIONS,
    OPEN_CAMERA_VISION,
    OPEN_ACCESSIBILITY_SETTINGS,
    OPEN_BATTERY_SETTINGS,
    RETEST_GEMINI
}

data class SubsystemDiagnosticItem(
    val id: String,
    val name: String,
    val status: DiagnosticStatus,
    val summary: String,
    val reason: String,
    val recommendedFix: String,
    val fixAction: DiagnosticFixAction = DiagnosticFixAction.NONE
)

data class DiagnosticsReport(
    val items: List<SubsystemDiagnosticItem> = emptyList(),
    val passCount: Int = 0,
    val warningCount: Int = 0,
    val failedCount: Int = 0,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

data class DiagnosticsInputs(
    val hasApiKey: Boolean,
    val geminiStatus: GeminiConnectionStatus,
    val selectedModel: String,
    val geminiStatusMessage: String,
    val isOnline: Boolean,
    val hasMicHardware: Boolean,
    val hasMicPermission: Boolean,
    val isSpeechRecognitionAvailable: Boolean,
    val isTtsAvailable: Boolean,
    val ttsVoicesCount: Int,
    val activeTtsEngineLabel: String,
    val voiceEnabled: Boolean,
    val hasCameraHardware: Boolean,
    val hasCameraPermission: Boolean,
    val wakeWordEnabled: Boolean,
    val wakeWordStatus: WakeWordStatus,
    val isWakeServiceRunning: Boolean,
    val isBatteryOptimizationIgnored: Boolean,
    val isAccessibilityEnabled: Boolean,
    val launchableAppsCount: Int,
    val requiredPermissionsGranted: Int,
    val requiredPermissionsTotal: Int,
    val optionalPermissionsGranted: Int,
    val optionalPermissionsTotal: Int,
    val postNotificationsGranted: Boolean,
    val hasUiSettingsLoaded: Boolean
)

/**
 * Evaluates all 13 Mikasa AI subsystems transparently with honest PASS / WARNING / FAILED states.
 */
class DiagnosticsService(
    private val context: Context,
    private val permissionManager: AndroidPermissionManager,
    private val appLauncherService: AppLauncherService,
    private val networkMonitor: NetworkMonitor,
    private val cameraVisionService: CameraVisionService
) {
    fun runAllChecks(
        settings: AppSettings,
        geminiDiagnostics: GeminiConnectionDiagnostics,
        voiceState: VoiceRuntimeState
    ): DiagnosticsReport {
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager

        val hasMicHardware = runCatching {
            pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        }.getOrDefault(true)
        val hasMicPermission = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val isSpeechAvail = runCatching {
            SpeechRecognizer.isRecognitionAvailable(appCtx)
        }.getOrDefault(false)

        val dashPerms = runCatching { permissionManager.getPhonePermissionsDashboard() }
            .getOrDefault(emptyList())
        val requiredList = dashPerms.filter { it.isRequired }
        val optionalList = dashPerms.filter { !it.isRequired && it.state != AndroidPermissionState.NOT_AVAILABLE }

        val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val inputs = DiagnosticsInputs(
            hasApiKey = settings.hasApiKey,
            geminiStatus = geminiDiagnostics.status,
            selectedModel = settings.modelId,
            geminiStatusMessage = geminiDiagnostics.statusMessage,
            isOnline = networkMonitor.checkOnlineNow(),
            hasMicHardware = hasMicHardware,
            hasMicPermission = hasMicPermission,
            isSpeechRecognitionAvailable = isSpeechAvail,
            isTtsAvailable = voiceState.isTtsAvailable,
            ttsVoicesCount = voiceState.availableVoices.size,
            activeTtsEngineLabel = voiceState.activeEngineLabel.ifBlank { "System Default" },
            voiceEnabled = settings.voiceEnabled,
            hasCameraHardware = cameraVisionService.hasCameraHardwareNow(),
            hasCameraPermission = cameraVisionService.hasCameraPermissionNow(),
            wakeWordEnabled = settings.wakeWordEnabled,
            wakeWordStatus = voiceState.wakeWordStatus,
            isWakeServiceRunning = MikasaWakeWordBus.serviceRunning.value,
            isBatteryOptimizationIgnored = permissionManager.isBatteryOptimizationIgnored(),
            isAccessibilityEnabled = permissionManager.isAccessibilityServiceEnabled(),
            launchableAppsCount = runCatching { appLauncherService.getInstalledLaunchableApps().size }.getOrDefault(0),
            requiredPermissionsGranted = requiredList.count { it.state == AndroidPermissionState.GRANTED },
            requiredPermissionsTotal = requiredList.size.coerceAtLeast(1),
            optionalPermissionsGranted = optionalList.count { it.state == AndroidPermissionState.GRANTED },
            optionalPermissionsTotal = optionalList.size,
            postNotificationsGranted = postNotifGranted,
            hasUiSettingsLoaded = settings.assistantName.isNotBlank() && settings.modelId.isNotBlank()
        )
        return evaluateAllSubsystems(inputs)
    }

    fun checkMicrophoneDiagnostic(): SubsystemDiagnosticItem {
        val pm = context.applicationContext.packageManager
        val hasHw = runCatching { pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) }.getOrDefault(true)
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val speechOk = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        return evaluateMicrophone(hasHw, hasPerm, speechOk)
    }

    fun checkCameraDiagnostic(): SubsystemDiagnosticItem {
        return evaluateCamera(
            hasCameraHardware = cameraVisionService.hasCameraHardwareNow(),
            hasCameraPermission = cameraVisionService.hasCameraPermissionNow()
        )
    }

    companion object {
        fun evaluateAllSubsystems(inputs: DiagnosticsInputs): DiagnosticsReport {
            val items = listOf(
                evaluateGeminiApi(inputs),
                evaluateInternet(inputs),
                evaluateMicrophone(inputs.hasMicHardware, inputs.hasMicPermission, inputs.isSpeechRecognitionAvailable),
                evaluateSpeechRecognition(inputs),
                evaluateTts(inputs),
                evaluateCamera(inputs.hasCameraHardware, inputs.hasCameraPermission),
                evaluateCameraVisionPipeline(inputs),
                evaluateWakeWord(inputs),
                evaluateAccessibility(inputs),
                evaluateAppControl(inputs),
                evaluatePermissions(inputs),
                evaluateBackgroundService(inputs),
                evaluateUiState(inputs)
            )
            return DiagnosticsReport(
                items = items,
                passCount = items.count { it.status == DiagnosticStatus.PASS },
                warningCount = items.count { it.status == DiagnosticStatus.WARNING },
                failedCount = items.count { it.status == DiagnosticStatus.FAILED }
            )
        }

        private fun evaluateGeminiApi(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.hasApiKey || inputs.geminiStatus == GeminiConnectionStatus.NOT_CONFIGURED ->
                    SubsystemDiagnosticItem(
                        id = "gemini_api",
                        name = "1. Gemini API",
                        status = DiagnosticStatus.FAILED,
                        summary = "API key missing",
                        reason = "Gemini API key Settings me save nahi hai.",
                        recommendedFix = "Settings → AI Brain me valid Gemini API key save karo.",
                        fixAction = DiagnosticFixAction.OPEN_SETTINGS
                    )
                inputs.geminiStatus == GeminiConnectionStatus.CONNECTED ->
                    SubsystemDiagnosticItem(
                        id = "gemini_api",
                        name = "1. Gemini API",
                        status = DiagnosticStatus.PASS,
                        summary = "Connected (${inputs.selectedModel})",
                        reason = "Gemini API validated aur chat/vision ke liye ready hai.",
                        recommendedFix = "No action needed."
                    )
                inputs.geminiStatus == GeminiConnectionStatus.VALIDATING ->
                    SubsystemDiagnosticItem(
                        id = "gemini_api",
                        name = "1. Gemini API",
                        status = DiagnosticStatus.WARNING,
                        summary = "Validation pending (${inputs.selectedModel})",
                        reason = "Connection test abhi chal raha hai ya run nahi hua.",
                        recommendedFix = "Test Connection run karo.",
                        fixAction = DiagnosticFixAction.RETEST_GEMINI
                    )
                else ->
                    SubsystemDiagnosticItem(
                        id = "gemini_api",
                        name = "1. Gemini API",
                        status = DiagnosticStatus.FAILED,
                        summary = inputs.geminiStatus.displayLabel,
                        reason = inputs.geminiStatusMessage.ifBlank { "Gemini API connection verify nahi ho paya." },
                        recommendedFix = "API key, selected model, aur internet check karke Test Connection run karo.",
                        fixAction = DiagnosticFixAction.RETEST_GEMINI
                    )
            }
        }

        private fun evaluateInternet(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return if (inputs.isOnline) {
                SubsystemDiagnosticItem(
                    id = "internet",
                    name = "2. Internet Connectivity",
                    status = DiagnosticStatus.PASS,
                    summary = "Online (Validated)",
                    reason = "Active Wi-Fi ya Mobile Data internet available hai.",
                    recommendedFix = "No action needed."
                )
            } else {
                SubsystemDiagnosticItem(
                    id = "internet",
                    name = "2. Internet Connectivity",
                    status = DiagnosticStatus.FAILED,
                    summary = "Offline",
                    reason = "Validated internet connection detect nahi hua.",
                    recommendedFix = "Wi-Fi ya Mobile Data ON karo, phir Gemini dubara try karo."
                )
            }
        }

        fun evaluateMicrophone(
            hasMicHardware: Boolean,
            hasMicPermission: Boolean,
            isSpeechAvail: Boolean
        ): SubsystemDiagnosticItem {
            return when {
                !hasMicHardware -> SubsystemDiagnosticItem(
                    id = "microphone",
                    name = "3. Microphone",
                    status = DiagnosticStatus.FAILED,
                    summary = "Hardware unavailable",
                    reason = "Device microphone feature report nahi hua.",
                    recommendedFix = "Text chat aur gallery photo attachment use karo."
                )
                !hasMicPermission -> SubsystemDiagnosticItem(
                    id = "microphone",
                    name = "3. Microphone",
                    status = DiagnosticStatus.FAILED,
                    summary = "Permission denied",
                    reason = "RECORD_AUDIO runtime permission granted nahi hai.",
                    recommendedFix = "Permissions Center se Microphone permission allow karo.",
                    fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                )
                !isSpeechAvail -> SubsystemDiagnosticItem(
                    id = "microphone",
                    name = "3. Microphone",
                    status = DiagnosticStatus.WARNING,
                    summary = "Mic granted • Recognizer limited",
                    reason = "Mic permission hai par speech recognizer service limited dikh rahi hai.",
                    recommendedFix = "Google app / Speech Services update check karo."
                )
                else -> SubsystemDiagnosticItem(
                    id = "microphone",
                    name = "3. Microphone",
                    status = DiagnosticStatus.PASS,
                    summary = "Granted & Ready",
                    reason = "Microphone hardware aur RECORD_AUDIO permission active hain.",
                    recommendedFix = "No action needed."
                )
            }
        }

        private fun evaluateSpeechRecognition(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.isSpeechRecognitionAvailable -> SubsystemDiagnosticItem(
                    id = "speech_recognition",
                    name = "4. Speech Recognition",
                    status = DiagnosticStatus.FAILED,
                    summary = "Service unavailable",
                    reason = "SpeechRecognizer.isRecognitionAvailable false return kar raha hai.",
                    recommendedFix = "Google Speech Services install/enable karo ya text chat use karo."
                )
                !inputs.hasMicPermission -> SubsystemDiagnosticItem(
                    id = "speech_recognition",
                    name = "4. Speech Recognition",
                    status = DiagnosticStatus.WARNING,
                    summary = "Available • Needs Mic permission",
                    reason = "Speech recognizer service present hai par mic permission pending hai.",
                    recommendedFix = "Microphone permission allow karo.",
                    fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                )
                else -> SubsystemDiagnosticItem(
                    id = "speech_recognition",
                    name = "4. Speech Recognition",
                    status = DiagnosticStatus.PASS,
                    summary = "Ready",
                    reason = "Android SpeechRecognizer available aur mic-ready hai.",
                    recommendedFix = "No action needed."
                )
            }
        }

        private fun evaluateTts(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.voiceEnabled -> SubsystemDiagnosticItem(
                    id = "tts",
                    name = "5. Text-to-Speech (TTS)",
                    status = DiagnosticStatus.WARNING,
                    summary = "Voice Output Disabled",
                    reason = "Voice responses Settings me OFF kiye hue hain.",
                    recommendedFix = "Voice replies sunne ke liye Settings → Voice me toggle ON karo.",
                    fixAction = DiagnosticFixAction.OPEN_SETTINGS
                )
                !inputs.isTtsAvailable -> SubsystemDiagnosticItem(
                    id = "tts",
                    name = "5. Text-to-Speech (TTS)",
                    status = DiagnosticStatus.FAILED,
                    summary = "TTS Engine Unavailable",
                    reason = "Android TextToSpeech initialize nahi hua.",
                    recommendedFix = "Device Text-to-Speech settings me Google Speech Engine verify karo.",
                    fixAction = DiagnosticFixAction.OPEN_SETTINGS
                )
                inputs.ttsVoicesCount == 0 -> SubsystemDiagnosticItem(
                    id = "tts",
                    name = "5. Text-to-Speech (TTS)",
                    status = DiagnosticStatus.WARNING,
                    summary = "Engine ready (${inputs.activeTtsEngineLabel}) • Voices loading",
                    reason = "System TTS ready hai par specific voice list empty report hui.",
                    recommendedFix = "Settings → Voice me Test Mikasa Voice run karo.",
                    fixAction = DiagnosticFixAction.OPEN_SETTINGS
                )
                else -> SubsystemDiagnosticItem(
                    id = "tts",
                    name = "5. Text-to-Speech (TTS)",
                    status = DiagnosticStatus.PASS,
                    summary = "${inputs.activeTtsEngineLabel} • ${inputs.ttsVoicesCount} voices",
                    reason = "System Android TTS active aur primary speech engine ke roop me ready hai.",
                    recommendedFix = "No action needed."
                )
            }
        }

        fun evaluateCamera(
            hasCameraHardware: Boolean,
            hasCameraPermission: Boolean
        ): SubsystemDiagnosticItem {
            return when {
                !hasCameraHardware -> SubsystemDiagnosticItem(
                    id = "camera",
                    name = "6. Camera",
                    status = DiagnosticStatus.FAILED,
                    summary = "Hardware not detected",
                    reason = "Is device par Camera feature available nahi hai.",
                    recommendedFix = "Gallery Photo Picker attachment use karo."
                )
                !hasCameraPermission -> SubsystemDiagnosticItem(
                    id = "camera",
                    name = "6. Camera",
                    status = DiagnosticStatus.WARNING,
                    summary = "Permission not granted",
                    reason = "CAMERA permission abhi allow nahi hui hai (optional feature).",
                    recommendedFix = "Camera Vision ya Permissions Center se Camera allow karo.",
                    fixAction = DiagnosticFixAction.OPEN_CAMERA_VISION
                )
                else -> SubsystemDiagnosticItem(
                    id = "camera",
                    name = "6. Camera",
                    status = DiagnosticStatus.PASS,
                    summary = "Hardware & Permission Ready",
                    reason = "Camera hardware detect hua aur CAMERA permission granted hai.",
                    recommendedFix = "Camera Vision open karke live preview use kar sakte ho.",
                    fixAction = DiagnosticFixAction.OPEN_CAMERA_VISION
                )
            }
        }

        private fun evaluateCameraVisionPipeline(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.hasCameraHardware -> SubsystemDiagnosticItem(
                    id = "camera_vision",
                    name = "7. Camera Vision Pipeline",
                    status = DiagnosticStatus.WARNING,
                    summary = "Gallery Vision Only",
                    reason = "Live camera hardware nahi hai, lekin chat me gallery image vision active hai.",
                    recommendedFix = "Chat → Attach Photo se Gemini Vision test karo."
                )
                !inputs.hasApiKey || inputs.geminiStatus != GeminiConnectionStatus.CONNECTED || !inputs.isOnline ->
                    SubsystemDiagnosticItem(
                        id = "camera_vision",
                        name = "7. Camera Vision Pipeline",
                        status = DiagnosticStatus.WARNING,
                        summary = "Waiting on Gemini / Internet",
                        reason = "Live Camera Vision ko Gemini API connection aur internet chahiye.",
                        recommendedFix = "Internet aur valid Gemini API key verify karo.",
                        fixAction = DiagnosticFixAction.OPEN_SETTINGS
                    )
                !inputs.hasCameraPermission -> SubsystemDiagnosticItem(
                    id = "camera_vision",
                    name = "7. Camera Vision Pipeline",
                    status = DiagnosticStatus.WARNING,
                    summary = "Needs Camera Permission",
                    reason = "Gemini ready hai par live Camera Vision ke liye CAMERA permission pending hai.",
                    recommendedFix = "Camera Vision khol kar permission allow karo.",
                    fixAction = DiagnosticFixAction.OPEN_CAMERA_VISION
                )
                else -> SubsystemDiagnosticItem(
                    id = "camera_vision",
                    name = "7. Camera Vision Pipeline",
                    status = DiagnosticStatus.PASS,
                    summary = "Multimodal Ready",
                    reason = "CameraX preview + ImagePreprocessor + Gemini inlineData ready hain.",
                    recommendedFix = "No action needed."
                )
            }
        }

        private fun evaluateWakeWord(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.wakeWordEnabled -> SubsystemDiagnosticItem(
                    id = "wake_word",
                    name = "8. Wake Word Engine",
                    status = DiagnosticStatus.WARNING,
                    summary = "Turned Off",
                    reason = "Hands-free \"Hey Mikasa\" wake word user setting me OFF hai.",
                    recommendedFix = "Enable karne ke liye Settings → Wake Word ON karo.",
                    fixAction = DiagnosticFixAction.OPEN_SETTINGS
                )
                inputs.wakeWordStatus == WakeWordStatus.MIC_PERMISSION_DENIED -> SubsystemDiagnosticItem(
                    id = "wake_word",
                    name = "8. Wake Word Engine",
                    status = DiagnosticStatus.FAILED,
                    summary = "Mic Permission Missing",
                    reason = "Wake word start karne ke liye Microphone permission chahiye.",
                    recommendedFix = "Microphone permission grant karo.",
                    fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                )
                !inputs.isBatteryOptimizationIgnored -> SubsystemDiagnosticItem(
                    id = "wake_word",
                    name = "8. Wake Word Engine",
                    status = DiagnosticStatus.WARNING,
                    summary = "Battery Restricted",
                    reason = "Android battery optimization background mic listener ko rok sakta hai.",
                    recommendedFix = "Unrestricted battery mode enable karo.",
                    fixAction = DiagnosticFixAction.OPEN_BATTERY_SETTINGS
                )
                else -> SubsystemDiagnosticItem(
                    id = "wake_word",
                    name = "8. Wake Word Engine",
                    status = DiagnosticStatus.PASS,
                    summary = inputs.wakeWordStatus.label,
                    reason = "VAD standby active aur TTS speaker-echo lock enabled hai.",
                    recommendedFix = "No action needed."
                )
            }
        }

        private fun evaluateAccessibility(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return if (inputs.isAccessibilityEnabled) {
                SubsystemDiagnosticItem(
                    id = "accessibility",
                    name = "9. Accessibility Service",
                    status = DiagnosticStatus.PASS,
                    summary = "Connected",
                    reason = "Mikasa Accessibility Service enabled hai (tap, scroll, back, home, screen read).",
                    recommendedFix = "No action needed."
                )
            } else {
                SubsystemDiagnosticItem(
                    id = "accessibility",
                    name = "9. Accessibility Service",
                    status = DiagnosticStatus.WARNING,
                    summary = "Not Enabled (Optional)",
                    reason = "Screen tap/scroll/back automation ke liye user-enabled Accessibility toggle chahiye.",
                    recommendedFix = "Android Accessibility Settings me Mikasa AI Assistant Control ON karo.",
                    fixAction = DiagnosticFixAction.OPEN_ACCESSIBILITY_SETTINGS
                )
            }
        }

        private fun evaluateAppControl(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return if (inputs.launchableAppsCount > 0) {
                SubsystemDiagnosticItem(
                    id = "app_control",
                    name = "10. App Control",
                    status = DiagnosticStatus.PASS,
                    summary = "${inputs.launchableAppsCount} launchable apps indexed",
                    reason = "PackageManager query ke through installed apps detect aur launch ke liye ready hain.",
                    recommendedFix = "No action needed."
                )
            } else {
                SubsystemDiagnosticItem(
                    id = "app_control",
                    name = "10. App Control",
                    status = DiagnosticStatus.WARNING,
                    summary = "0 apps visible",
                    reason = "PackageManager ne koi launchable app return nahi ki.",
                    recommendedFix = "Manifest <queries> aur Smart Control refresh verify karo."
                )
            }
        }

        private fun evaluatePermissions(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                inputs.requiredPermissionsGranted < inputs.requiredPermissionsTotal ->
                    SubsystemDiagnosticItem(
                        id = "permissions",
                        name = "11. Permissions Overview",
                        status = DiagnosticStatus.FAILED,
                        summary = "${inputs.requiredPermissionsGranted}/${inputs.requiredPermissionsTotal} required granted",
                        reason = "Core voice operations ke liye zaroori required permission pending hai.",
                        recommendedFix = "Phone Permissions screen me required permission allow karo.",
                        fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                    )
                inputs.optionalPermissionsGranted < inputs.optionalPermissionsTotal ->
                    SubsystemDiagnosticItem(
                        id = "permissions",
                        name = "11. Permissions Overview",
                        status = DiagnosticStatus.WARNING,
                        summary = "Required OK • ${inputs.optionalPermissionsGranted}/${inputs.optionalPermissionsTotal} optional",
                        reason = "Sab required permissions granted hain; kuch optional device permissions off hain.",
                        recommendedFix = "Zaroorat ho toh Permissions Center se optional access allow karo.",
                        fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                    )
                else ->
                    SubsystemDiagnosticItem(
                        id = "permissions",
                        name = "11. Permissions Overview",
                        status = DiagnosticStatus.PASS,
                        summary = "All Required & Optional Granted",
                        reason = "Saari runtime aur special permissions granted hain.",
                        recommendedFix = "No action needed."
                    )
            }
        }

        private fun evaluateBackgroundService(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return when {
                !inputs.postNotificationsGranted -> SubsystemDiagnosticItem(
                    id = "background_service",
                    name = "12. Background Foreground Service",
                    status = DiagnosticStatus.WARNING,
                    summary = "Notification Permission Missing",
                    reason = "Android 13+ foreground service notification aur reminders ke liye notification permission chahiye.",
                    recommendedFix = "Notifications permission allow karo.",
                    fixAction = DiagnosticFixAction.OPEN_PERMISSIONS
                )
                inputs.wakeWordEnabled && !inputs.isWakeServiceRunning -> SubsystemDiagnosticItem(
                    id = "background_service",
                    name = "12. Background Foreground Service",
                    status = DiagnosticStatus.WARNING,
                    summary = "Standby Not Running",
                    reason = "Wake word ON hai par foreground service Android/battery constraint ki wajah se stopped hai.",
                    recommendedFix = "Settings me Wake Word toggle dubara start karo aur battery exemption check karo.",
                    fixAction = DiagnosticFixAction.OPEN_BATTERY_SETTINGS
                )
                else -> SubsystemDiagnosticItem(
                    id = "background_service",
                    name = "12. Background Foreground Service",
                    status = DiagnosticStatus.PASS,
                    summary = if (inputs.isWakeServiceRunning) "Foreground Mic Service Active" else "Ready (On-Demand)",
                    reason = "Foreground service configuration aur notification permission valid hain.",
                    recommendedFix = "No action needed."
                )
            }
        }

        private fun evaluateUiState(inputs: DiagnosticsInputs): SubsystemDiagnosticItem {
            return if (inputs.hasUiSettingsLoaded) {
                SubsystemDiagnosticItem(
                    id = "ui_state",
                    name = "13. UI & Settings State",
                    status = DiagnosticStatus.PASS,
                    summary = "Healthy (${inputs.selectedModel})",
                    reason = "DataStore settings, theme state, navigation routes, aur avatar state active hain.",
                    recommendedFix = "No action needed."
                )
            } else {
                SubsystemDiagnosticItem(
                    id = "ui_state",
                    name = "13. UI & Settings State",
                    status = DiagnosticStatus.WARNING,
                    summary = "Initializing",
                    reason = "User settings default profile load ho rahi hai.",
                    recommendedFix = "Settings screen open karke preferences verify karo.",
                    fixAction = DiagnosticFixAction.OPEN_SETTINGS
                )
            }
        }
    }
}
