package com.example.types

enum class CommandActionStatus(val badgeText: String) {
    SUPPORTED("Supported"),
    UNSUPPORTED("Unsupported"),
    NEEDS_PERMISSION("Needs Permission"),
    NEEDS_CONFIRMATION("Needs Confirmation")
}

enum class CommandSafetyTier(val label: String) {
    SAFE("Safe"),
    CONFIRM_REQUIRED("Confirmation Required"),
    UNSUPPORTED("Unsupported")
}

enum class CommandIntent(
    val displayLabel: String,
    val requiresNativePhase2: Boolean,
    val requiresAndroidPermission: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val safetyTier: CommandSafetyTier = if (requiresConfirmation) {
        CommandSafetyTier.CONFIRM_REQUIRED
    } else if (requiresNativePhase2) {
        CommandSafetyTier.UNSUPPORTED
    } else {
        CommandSafetyTier.SAFE
    }
) {
    OPEN_APP("Open App", false, false, false),
    CLOSE_SUPPORTED_APP("Close App", true, false, false, CommandSafetyTier.UNSUPPORTED),
    OPEN_WHATSAPP("Open WhatsApp", false, false, false),
    OPEN_INSTAGRAM("Open Instagram", false, false, false),
    OPEN_SETTINGS("Open Settings", false, false, false),
    OPEN_MAPS("Open Maps", false, false, false),
    OPEN_DIALER("Open Dialer", false, false, false),
    OPEN_MESSAGING("Open Messaging", false, false, false),
    PHONE_CALL("Phone Call", false, false, true, CommandSafetyTier.CONFIRM_REQUIRED),
    PLAY_YOUTUBE("YouTube", false, false, false),
    PLAY_MUSIC("Play Music", false, false, false),
    MEDIA_PLAY("Media Play", false, false, false),
    MEDIA_PAUSE("Media Pause", false, false, false),
    MEDIA_NEXT("Next Track", false, false, false),
    MEDIA_PREVIOUS("Previous Track", false, false, false),
    NEXT_TRACK("Next Track", false, false, false),
    PREVIOUS_TRACK("Previous Track", false, false, false),
    VOLUME_CONTROL("Volume Control", false, false, false),
    FLASHLIGHT_ON("Flashlight On", false, false, false),
    FLASHLIGHT_OFF("Flashlight Off", false, false, false),
    BRIGHTNESS_UP("Brightness Up", false, true, false),
    BRIGHTNESS_DOWN("Brightness Down", false, true, false),
    BRIGHTNESS_SET("Set Brightness", false, true, false),
    QUICK_SETTINGS("Quick Settings", false, true, false),
    NETWORK_INFO("Network Info", false, false, false),
    BATTERY_INFO("Battery Info", false, false, false),
    STORAGE_INFO("Storage Info", false, false, false),
    DEVICE_INFO("Device Info", false, false, false),
    GET_LOCATION("Get Location", false, true, false),
    READ_NOTIFICATIONS("Read Notifications", false, true, false),
    SCREEN_TAP("Screen Tap", false, true, true, CommandSafetyTier.CONFIRM_REQUIRED),
    LONG_PRESS("Long Press", false, true, true, CommandSafetyTier.CONFIRM_REQUIRED),
    SCREEN_SCROLL("Screen Scroll", false, true, false),
    SCROLL_TO_EDGE("Scroll To Edge", false, true, false),
    SCREEN_SWIPE("Screen Swipe", false, true, false),
    FOCUS_FIELD("Focus Text Field", false, true, false),
    SELECT_ELEMENT("Select Element", false, true, false),
    TYPE_TEXT("Type Text", false, true, true, CommandSafetyTier.CONFIRM_REQUIRED),
    BACK("Back", false, true, false),
    NAVIGATE_FORWARD("Navigate Forward", false, true, false),
    HOME("Home", false, true, false),
    RECENTS("Recent Apps", false, true, false),
    WAKE_WORD_CONTROL("Wake Word Control", false, false, false),
    SEND_WHATSAPP_MESSAGE("Send WhatsApp Message", false, false, true, CommandSafetyTier.CONFIRM_REQUIRED),
    SEND_MESSAGE("Send Message", false, false, true, CommandSafetyTier.CONFIRM_REQUIRED),

    // Phase 4 Intents (Local + Modular Execution)
    CREATE_REMINDER("Create Reminder", false, false, false),
    CREATE_ROUTINE("Create Routine", false, false, false),
    SAVE_MEMORY("Save Memory", false, false, false),
    DELETE_MEMORY("Delete Memory", false, false, false),
    SEARCH_MEMORY("Search Memory", false, false, false),
    START_STUDY_MODE("Study Mode", false, false, false),
    START_CODING_MODE("Coding Mode", false, false, false),
    RUN_CUSTOM_COMMAND("Custom Command", false, false, false),
    SHOW_TODAY_PLAN("Today's Plan", false, false, false),
    SHOW_TOMORROW_PLAN("Tomorrow's Plan", false, false, false),
    OPEN_CAMERA_VISION("Camera Vision", false, true, false),
    ANALYZE_CAMERA("Analyze Camera", false, true, false),

    PHONE_ACTION("Phone Action", true, true, true, CommandSafetyTier.UNSUPPORTED),
    SCREEN_ACTION("Screen Action", false, true, false),
    SEARCH_WEB("Search Web", false, false, false),
    GENERATE_IMAGE("Generate Image", false, false, false),
    STUDY_HELP("Study Help", false, false, false),
    CODING_HELP("Coding Help", false, false, false),
    GENERAL_CHAT("Conversation", false, false, false)
}

data class StructuredCommandPayload(
    val intent: String,
    val appName: String? = null,
    val target: String? = null,
    val text: String? = null,
    val direction: String? = null,
    val value: String? = null
)

data class ParsedCommand(
    val intent: CommandIntent,
    val rawInput: String,
    val targetEntity: String? = null,
    val messageBody: String? = null,
    val confidence: Float = 0.0f,
    val structuredPayload: StructuredCommandPayload? = null
)

sealed interface CommandExecutionResult {
    val actionStatus: CommandActionStatus

    data class HandledByAI(
        val intent: CommandIntent,
        val enrichedPrompt: String? = null,
        override val actionStatus: CommandActionStatus = CommandActionStatus.SUPPORTED
    ) : CommandExecutionResult

    data class ExecutedNatively(
        val intent: CommandIntent,
        val message: String,
        val navigationRoute: String? = null,
        override val actionStatus: CommandActionStatus = CommandActionStatus.SUPPORTED
    ) : CommandExecutionResult

    data class ConfirmationRequired(
        val parsedCommand: ParsedCommand,
        val promptMessage: String,
        override val actionStatus: CommandActionStatus = CommandActionStatus.NEEDS_CONFIRMATION
    ) : CommandExecutionResult

    data class PermissionRequired(
        val intent: CommandIntent,
        val message: String,
        val permissionDomainName: String,
        override val actionStatus: CommandActionStatus = CommandActionStatus.NEEDS_PERMISSION
    ) : CommandExecutionResult

    data class UnsupportedInPhase1(
        val intent: CommandIntent,
        val message: String,
        override val actionStatus: CommandActionStatus = if (intent.requiresAndroidPermission) {
            CommandActionStatus.NEEDS_PERMISSION
        } else {
            CommandActionStatus.UNSUPPORTED
        }
    ) : CommandExecutionResult
}
