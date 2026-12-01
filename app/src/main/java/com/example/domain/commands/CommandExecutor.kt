package com.example.domain.commands

import com.example.android.accessibility.MikasaAccessibilityService
import com.example.android.accessibility.SwipeDirection
import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.AppLauncherService
import com.example.android.apps.YouTubeActionOutcome
import com.example.android.apps.YouTubeService
import com.example.android.device.BrightnessOutcome
import com.example.android.device.BrightnessService
import com.example.android.device.DeviceInfoService
import com.example.android.device.FlashlightOutcome
import com.example.android.device.FlashlightService
import com.example.android.device.NetworkInfoService
import com.example.android.location.LocationLookupResult
import com.example.android.location.LocationService
import com.example.android.media.AudioStreamTarget
import com.example.android.media.MediaAction
import com.example.android.media.MediaControlOutcome
import com.example.android.media.MediaControlService
import com.example.android.notifications.NotificationAccessManager
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.PermissionDomain
import com.example.android.phone.PhoneActionOutcome
import com.example.android.phone.PhoneActionService
import com.example.managers.QuickSettingTarget
import com.example.managers.QuickSettingsManager
import com.example.managers.QuickSettingsOutcome
import com.example.services.ContextManager
import com.example.services.CustomCommandService
import com.example.services.MemoryExtractor
import com.example.services.MemoryService
import com.example.services.ReminderService
import com.example.services.RoutineRunOutcome
import com.example.services.RoutineService
import com.example.services.StudyModeService
import com.example.types.CommandActionStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.CustomCommandActionType
import com.example.types.MemorySaveResult
import com.example.types.ParsedCommand
import com.example.types.RoutineActionType
import com.example.types.RoutineTriggerType
import java.util.Locale

class CommandExecutor(
    private val permissionManager: AndroidPermissionManager,
    private val appLauncherService: AppLauncherService,
    private val youTubeService: YouTubeService,
    private val mediaControlService: MediaControlService,
    private val locationService: LocationService,
    private val notificationAccessManager: NotificationAccessManager,
    private val confirmationService: ActionConfirmationService,
    private val memoryService: MemoryService? = null,
    private val reminderService: ReminderService? = null,
    private val routineService: RoutineService? = null,
    private val customCommandService: CustomCommandService? = null,
    private val studyModeService: StudyModeService? = null,
    private val isMemoryEnabledProvider: () -> Boolean = { true },
    private val flashlightService: FlashlightService? = null,
    private val brightnessService: BrightnessService? = null,
    private val networkInfoService: NetworkInfoService? = null,
    private val deviceInfoService: DeviceInfoService? = null,
    private val phoneActionService: PhoneActionService? = null,
    private val quickSettingsManager: QuickSettingsManager? = null,
    private val contextManager: ContextManager? = null,
    private val isPhoneControlEnabledProvider: () -> Boolean = { true },
    private val isMediaControlEnabledProvider: () -> Boolean = { true },
    private val isConfirmationEnabledProvider: () -> Boolean = { true },
    private val preferredUserNameProvider: () -> String = { "Avinash" },
    private val onWakeWordToggleRequested: ((Boolean) -> String)? = null,
    private val onCameraAnalyzeRequested: ((String) -> Unit)? = null
) {
    private val memoryExtractor = MemoryExtractor()

    suspend fun execute(
        parsed: ParsedCommand,
        bypassConfirmation: Boolean = false
    ): CommandExecutionResult {
        if (!parsed.intent.requiresNativePhase2 &&
            parsed.intent in setOf(
                CommandIntent.GENERAL_CHAT,
                CommandIntent.STUDY_HELP,
                CommandIntent.CODING_HELP,
                CommandIntent.SEARCH_WEB
            )
        ) {
            return CommandExecutionResult.HandledByAI(
                intent = parsed.intent,
                actionStatus = CommandActionStatus.SUPPORTED
            )
        }

        if (parsed.intent == CommandIntent.CLOSE_SUPPORTED_APP) {
            return CommandExecutionResult.UnsupportedInPhase1(
                intent = parsed.intent,
                message = "Ye command abhi available nahi hai.",
                actionStatus = CommandActionStatus.UNSUPPORTED
            )
        }
        if (parsed.intent == CommandIntent.PHONE_ACTION) {
            return CommandExecutionResult.UnsupportedInPhase1(
                intent = parsed.intent,
                message = "I can't perform that action on this device.",
                actionStatus = CommandActionStatus.NEEDS_PERMISSION
            )
        }

        if (parsed.intent in phoneAndDeviceControlIntents && !isPhoneControlEnabledProvider()) {
            return CommandExecutionResult.UnsupportedInPhase1(
                intent = parsed.intent,
                message = "Phone & App Control abhi Settings me disabled hai.",
                actionStatus = CommandActionStatus.UNSUPPORTED
            )
        }

        if (parsed.intent in mediaControlIntents && !isMediaControlEnabledProvider()) {
            return CommandExecutionResult.UnsupportedInPhase1(
                intent = parsed.intent,
                message = "Media Control abhi Settings me disabled hai.",
                actionStatus = CommandActionStatus.UNSUPPORTED
            )
        }

        val highRiskConfirmation = confirmationService.isFinancialOrSecuritySensitive(parsed)
        val shouldConfirm = !bypassConfirmation &&
            (highRiskConfirmation || (isConfirmationEnabledProvider() && confirmationService.requiresConfirmation(parsed)))

        if (shouldConfirm) {
            val pending = confirmationService.requestConfirmation(parsed)
            return CommandExecutionResult.ConfirmationRequired(
                parsedCommand = parsed,
                promptMessage = pending.promptMessage
            )
        }

        return when (parsed.intent) {
            CommandIntent.RUN_CUSTOM_COMMAND -> executeCustomCommand(parsed)

            CommandIntent.CREATE_REMINDER -> {
                val service = reminderService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.CREATE_REMINDER,
                        "Reminder service abhi ready nahi hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                val item = service.createFromNaturalCommand(parsed.rawInput)
                val notif = service.tryPostReminderNotification(item)
                contextManager?.recordExecutedAction(CommandIntent.CREATE_REMINDER, item.title)
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.CREATE_REMINDER,
                    message = "Reminder set kar diya: **${item.title}** (${item.scheduledTimeLabel}).\n${notif.note}"
                )
            }

            CommandIntent.CREATE_ROUTINE -> {
                val service = routineService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.CREATE_ROUTINE,
                        "Routine service abhi ready nahi hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                val lower = parsed.rawInput.lowercase()
                val time = if (lower.contains("morning") || lower.contains("subah")) "07:00 AM"
                else if (lower.contains("night") || lower.contains("raat")) "09:30 PM"
                else "06:00 PM"
                val name = when {
                    lower.contains("study") || lower.contains("padhai") -> "Study Routine"
                    lower.contains("coding") -> "Coding Practice Routine"
                    else -> "Daily Productivity Routine"
                }
                val item = service.createRoutine(
                    name = name,
                    triggerType = RoutineTriggerType.DAILY,
                    timeLabel = time,
                    repeatDays = "Daily",
                    actionType = RoutineActionType.START_STUDY_MODE,
                    actionPayload = parsed.rawInput
                )
                contextManager?.recordExecutedAction(CommandIntent.CREATE_ROUTINE, item.name)
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.CREATE_ROUTINE,
                    message = "Routine '${item.name}' (${item.timeLabel}, ${item.repeatDays}) create kar diya hai! Routines screen me customize kar sakte ho.",
                    navigationRoute = "routines"
                )
            }

            CommandIntent.SAVE_MEMORY -> {
                val mem = memoryService ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)
                val outcome = memoryExtractor.analyzeMessage(parsed.rawInput, mem.memories.value)
                if (outcome.blockedSensitive) {
                    return CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        "Security ke liye main OTP, password, API key ya card details permanent memory me save nahi karti."
                    )
                }
                val item = outcome.directSaveItem
                    ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)
                when (
                    val res = mem.addMemoryDetailed(
                        type = item.type,
                        content = item.content,
                        preferenceKey = item.preferenceKey,
                        isPinned = true,
                        respectPausedState = true,
                        memoryEnabled = isMemoryEnabledProvider()
                    )
                ) {
                    is MemorySaveResult.Saved -> CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        "Theek hai, maine memory me save kar liya (${res.item.type.label}): \"${res.item.content}\""
                    )
                    MemorySaveResult.Duplicate -> CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        "Ye baat pehle se memory me saved hai."
                    )
                    MemorySaveResult.Paused -> CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        "Memory abhi paused hai. Settings → Memory me ON karne ke baad save kar sakte ho."
                    )
                    MemorySaveResult.SensitiveBlocked -> CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        "Sensitive details ko permanent memory me save nahi kiya ja sakta."
                    )
                    is MemorySaveResult.Failed -> CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SAVE_MEMORY,
                        res.message
                    )
                }
            }

            CommandIntent.DELETE_MEMORY -> {
                val mem = memoryService ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)
                val query = parsed.rawInput
                    .replace(Regex("""(?i)(memory se delete|delete memory|forget that|yaad mat rakh|bhool jao|mera|my|from memory)"""), " ")
                    .trim()
                val matches = if (query.length >= 3) mem.searchMemories(query) else emptyList()
                if (matches.isEmpty()) {
                    CommandExecutionResult.ExecutedNatively(
                        CommandIntent.DELETE_MEMORY,
                        "Matching memory nahi mili. Memory Center me ja kar exact item delete kar sakte ho.",
                        navigationRoute = "memory"
                    )
                } else {
                    matches.forEach { mem.removeMemory(it.id) }
                    CommandExecutionResult.ExecutedNatively(
                        CommandIntent.DELETE_MEMORY,
                        "${matches.size} matching memory item delete kar diya hai."
                    )
                }
            }

            CommandIntent.SEARCH_MEMORY -> {
                val mem = memoryService ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)
                val all = mem.memories.value
                val msg = if (all.isEmpty()) {
                    "Abhi koi memory saved nahi hai."
                } else {
                    "Saved memories (${all.size}):\n" + all.take(6).joinToString("\n") { "• [${it.type.label}] ${it.content}" }
                }
                CommandExecutionResult.ExecutedNatively(CommandIntent.SEARCH_MEMORY, msg)
            }

            CommandIntent.SHOW_TODAY_PLAN, CommandIntent.SHOW_TOMORROW_PLAN -> {
                val rService = routineService
                val remList = reminderService?.reminders?.value.orEmpty()
                val summary = rService?.buildPlanSummary(
                    forTomorrow = parsed.intent == CommandIntent.SHOW_TOMORROW_PLAN,
                    reminders = remList
                ) ?: "Plan data abhi available nahi hai."
                CommandExecutionResult.ExecutedNatively(parsed.intent, summary)
            }

            CommandIntent.START_STUDY_MODE -> {
                studyModeService?.startSession(
                    subject = "Study Session",
                    topic = "Focused Revision",
                    durationMinutes = 45,
                    focusMode = false
                )
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.START_STUDY_MODE,
                    message = "Study Mode open kar rahi hoon! Apna subject aur topic select karo.",
                    navigationRoute = "study_mode"
                )
            }

            CommandIntent.START_CODING_MODE -> {
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.START_CODING_MODE,
                    message = "Coding Mode open kar rahi hoon! Language choose karo aur apna code ya error paste karo.",
                    navigationRoute = "coding_mode"
                )
            }

            CommandIntent.WAKE_WORD_CONTROL -> {
                val enable = !parsed.targetEntity.equals("OFF", ignoreCase = true)
                val msg = onWakeWordToggleRequested?.invoke(enable)
                    ?: if (enable) "Wake word Settings → Wake Word me enable kar sakte ho." else "Wake word off kar diya hai."
                CommandExecutionResult.ExecutedNatively(CommandIntent.WAKE_WORD_CONTROL, msg)
            }

            CommandIntent.OPEN_CAMERA_VISION -> {
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.OPEN_CAMERA_VISION,
                    message = "Camera Vision open kar rahi hoon.",
                    navigationRoute = "camera_vision"
                )
            }

            CommandIntent.ANALYZE_CAMERA -> {
                val question = parsed.messageBody?.takeIf { it.isNotBlank() } ?: parsed.rawInput
                onCameraAnalyzeRequested?.invoke(question)
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.ANALYZE_CAMERA,
                    message = "Camera Vision khol kar scene dekh rahi hoon.",
                    navigationRoute = "camera_vision"
                )
            }

            CommandIntent.OPEN_APP -> {
                val target = parsed.targetEntity.orEmpty()
                val userName = preferredUserNameProvider().ifBlank { "Avinash" }
                val outcome = if (target.contains(".") && !target.contains(" ")) {
                    appLauncherService.launchAppByPackage(target, parsed.messageBody)
                } else {
                    appLauncherService.launchAppByName(target)
                }
                when (outcome) {
                    is AppLaunchOutcome.Launched -> {
                        contextManager?.recordExecutedAction(CommandIntent.OPEN_APP, outcome.appName)
                        CommandExecutionResult.ExecutedNatively(
                            CommandIntent.OPEN_APP,
                            "${outcome.appName} khol rahi hoon."
                        )
                    }
                    is AppLaunchOutcome.MultipleMatches -> {
                        contextManager?.setPendingAppCandidates(outcome.candidates)
                        val optionsList = outcome.candidates
                            .mapIndexed { idx, app -> "${idx + 1}. ${app.appName}" }
                            .joinToString("\n")
                        CommandExecutionResult.ExecutedNatively(
                            CommandIntent.OPEN_APP,
                            "Mujhe \"${outcome.requestedName}\" ke liye multiple matching apps mile hain. Kaunsa open karu?\n$optionsList"
                        )
                    }
                    is AppLaunchOutcome.NotFound ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_APP,
                            "$userName, ye app installed nahi hai — mujhe ${outcome.requestedName} tumhare phone me nahi mili.",
                            CommandActionStatus.UNSUPPORTED
                        )
                    is AppLaunchOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_APP,
                            outcome.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.OPEN_WHATSAPP -> {
                val userName = preferredUserNameProvider().ifBlank { "Avinash" }
                when (appLauncherService.launchAppByName("WhatsApp")) {
                    is AppLaunchOutcome.Launched -> {
                        contextManager?.recordExecutedAction(CommandIntent.OPEN_WHATSAPP, "WhatsApp")
                        CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_WHATSAPP, "WhatsApp khol rahi hoon.")
                    }
                    else ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_WHATSAPP,
                            "$userName, WhatsApp mere device par available nahi hai.",
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.OPEN_INSTAGRAM -> {
                val userName = preferredUserNameProvider().ifBlank { "Avinash" }
                when (appLauncherService.launchAppByName("Instagram")) {
                    is AppLaunchOutcome.Launched -> {
                        contextManager?.recordExecutedAction(CommandIntent.OPEN_INSTAGRAM, "Instagram")
                        CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_INSTAGRAM, "Instagram khol rahi hoon.")
                    }
                    else ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_INSTAGRAM,
                            "$userName, Instagram mere device par available nahi hai.",
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.OPEN_SETTINGS -> {
                if (appLauncherService.openSystemSettings()) {
                    contextManager?.recordExecutedAction(CommandIntent.OPEN_SETTINGS, "Settings")
                    CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_SETTINGS, "Android Settings open kar diya.")
                } else {
                    CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.OPEN_SETTINGS,
                        "Ye command abhi available nahi hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                }
            }

            CommandIntent.OPEN_MAPS -> {
                if (appLauncherService.openMaps(parsed.targetEntity)) {
                    contextManager?.recordExecutedAction(CommandIntent.OPEN_MAPS, "Maps")
                    CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_MAPS, "Maps open kar diya.")
                } else {
                    CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.OPEN_MAPS,
                        "Maps app is device par available nahi hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                }
            }

            CommandIntent.OPEN_DIALER -> {
                val svc = phoneActionService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.OPEN_DIALER,
                        "Dialer service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                when (val out = svc.openDialer()) {
                    is PhoneActionOutcome.Opened -> {
                        contextManager?.recordExecutedAction(CommandIntent.OPEN_DIALER, "Dialer")
                        CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_DIALER, out.summary)
                    }
                    is PhoneActionOutcome.NeedsContactsPermission ->
                        CommandExecutionResult.PermissionRequired(
                            CommandIntent.OPEN_DIALER,
                            "Contacts access permission required hai.",
                            PermissionDomain.CONTACTS.name
                        )
                    is PhoneActionOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_DIALER,
                            out.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.OPEN_MESSAGING -> {
                val svc = phoneActionService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.OPEN_MESSAGING,
                        "Messaging service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                when (val out = svc.openMessagingApp()) {
                    is PhoneActionOutcome.Opened -> {
                        contextManager?.recordExecutedAction(CommandIntent.OPEN_MESSAGING, "Messages")
                        CommandExecutionResult.ExecutedNatively(CommandIntent.OPEN_MESSAGING, out.summary)
                    }
                    is PhoneActionOutcome.NeedsContactsPermission ->
                        CommandExecutionResult.PermissionRequired(
                            CommandIntent.OPEN_MESSAGING,
                            "Contacts permission required hai.",
                            PermissionDomain.CONTACTS.name
                        )
                    is PhoneActionOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.OPEN_MESSAGING,
                            out.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.PHONE_CALL -> {
                val svc = phoneActionService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.PHONE_CALL,
                        "Phone dialer service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                when (val out = svc.prepareCallToTarget(parsed.targetEntity)) {
                    is PhoneActionOutcome.Opened -> {
                        contextManager?.recordExecutedAction(CommandIntent.PHONE_CALL, parsed.targetEntity)
                        CommandExecutionResult.ExecutedNatively(CommandIntent.PHONE_CALL, out.summary)
                    }
                    is PhoneActionOutcome.NeedsContactsPermission ->
                        CommandExecutionResult.PermissionRequired(
                            CommandIntent.PHONE_CALL,
                            "${out.contactName} ka number dhoondhne ke liye Contacts permission enable karo.",
                            PermissionDomain.CONTACTS.name
                        )
                    is PhoneActionOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.PHONE_CALL,
                            out.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.FLASHLIGHT_ON, CommandIntent.FLASHLIGHT_OFF -> {
                val enable = parsed.intent == CommandIntent.FLASHLIGHT_ON
                val svc = flashlightService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        parsed.intent,
                        "Flashlight service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                when (val out = svc.setFlashlight(enable)) {
                    is FlashlightOutcome.Toggled -> {
                        contextManager?.recordExecutedAction(parsed.intent, "Flashlight")
                        CommandExecutionResult.ExecutedNatively(parsed.intent, out.summary)
                    }
                    is FlashlightOutcome.Unsupported ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            parsed.intent,
                            "I can't perform that action on this device. ${out.reason}",
                            CommandActionStatus.UNSUPPORTED
                        )
                    is FlashlightOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            parsed.intent,
                            "I can't perform that action on this device. ${out.reason}",
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.BRIGHTNESS_UP, CommandIntent.BRIGHTNESS_DOWN -> {
                val increase = parsed.intent == CommandIntent.BRIGHTNESS_UP
                val svc = brightnessService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        parsed.intent,
                        "Brightness service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                when (val out = svc.adjustBrightness(increase)) {
                    is BrightnessOutcome.Updated -> {
                        contextManager?.recordExecutedAction(parsed.intent, "Brightness")
                        CommandExecutionResult.ExecutedNatively(parsed.intent, out.summary)
                    }
                    is BrightnessOutcome.PermissionRequired ->
                        CommandExecutionResult.PermissionRequired(
                            intent = parsed.intent,
                            message = out.reason,
                            permissionDomainName = PermissionDomain.WRITE_SETTINGS.name
                        )
                    is BrightnessOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            parsed.intent,
                            out.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.BRIGHTNESS_SET -> {
                val svc = brightnessService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        parsed.intent,
                        "Brightness service unavailable.",
                        CommandActionStatus.UNSUPPORTED
                    )
                if (parsed.targetEntity.equals("READ", ignoreCase = true)) {
                    val state = svc.getCurrentBrightnessState()
                    val modeText = if (state.isAutomaticMode) "Automatic" else "Manual"
                    CommandExecutionResult.ExecutedNatively(
                        parsed.intent,
                        "Current screen brightness is ${state.levelPercent}% ($modeText mode)."
                    )
                } else {
                    val pct = parsed.targetEntity?.toIntOrNull() ?: 70
                    when (val out = svc.setBrightnessPercent(pct)) {
                        is BrightnessOutcome.Updated -> {
                            contextManager?.recordExecutedAction(parsed.intent, "Brightness")
                            CommandExecutionResult.ExecutedNatively(parsed.intent, out.summary)
                        }
                        is BrightnessOutcome.PermissionRequired ->
                            CommandExecutionResult.PermissionRequired(
                                intent = parsed.intent,
                                message = out.reason,
                                permissionDomainName = PermissionDomain.WRITE_SETTINGS.name
                            )
                        is BrightnessOutcome.Failed ->
                            CommandExecutionResult.UnsupportedInPhase1(
                                parsed.intent,
                                out.reason,
                                CommandActionStatus.UNSUPPORTED
                            )
                    }
                }
            }

            CommandIntent.QUICK_SETTINGS -> {
                val qsm = quickSettingsManager
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        parsed.intent,
                        "Quick Settings manager is unavailable.",
                        CommandActionStatus.UNSUPPORTED
                    )
                val target = runCatching {
                    QuickSettingTarget.valueOf(parsed.targetEntity ?: "QUICK_SETTINGS_PANEL")
                }.getOrDefault(QuickSettingTarget.QUICK_SETTINGS_PANEL)
                when (val outcome = qsm.openSystemControlPanel(target)) {
                    is QuickSettingsOutcome.Executed -> {
                        contextManager?.recordExecutedAction(parsed.intent, target.name)
                        CommandExecutionResult.ExecutedNatively(parsed.intent, outcome.message)
                    }
                    is QuickSettingsOutcome.AccessibilityRequired ->
                        CommandExecutionResult.PermissionRequired(
                            intent = parsed.intent,
                            message = outcome.message,
                            permissionDomainName = PermissionDomain.ACCESSIBILITY.name
                        )
                    is QuickSettingsOutcome.RestrictedWithPanel ->
                        CommandExecutionResult.ExecutedNatively(parsed.intent, outcome.message)
                }
            }

            CommandIntent.NETWORK_INFO -> {
                val svc = networkInfoService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.NETWORK_INFO,
                        "Network info service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                val summary = svc.getNetworkStatus()
                contextManager?.recordExecutedAction(CommandIntent.NETWORK_INFO, "Network")
                CommandExecutionResult.ExecutedNatively(CommandIntent.NETWORK_INFO, summary.summaryText)
            }

            CommandIntent.BATTERY_INFO -> {
                val svc = deviceInfoService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.BATTERY_INFO,
                        "Battery info service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                CommandExecutionResult.ExecutedNatively(CommandIntent.BATTERY_INFO, svc.getBatterySummary())
            }

            CommandIntent.STORAGE_INFO -> {
                val svc = deviceInfoService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.STORAGE_INFO,
                        "Storage info service unavailable.",
                        CommandActionStatus.UNSUPPORTED
                    )
                CommandExecutionResult.ExecutedNatively(CommandIntent.STORAGE_INFO, svc.getStorageDetails().summaryText)
            }

            CommandIntent.DEVICE_INFO -> {
                val svc = deviceInfoService
                    ?: return CommandExecutionResult.UnsupportedInPhase1(
                        CommandIntent.DEVICE_INFO,
                        "Device info service unavailable hai.",
                        CommandActionStatus.UNSUPPORTED
                    )
                CommandExecutionResult.ExecutedNatively(CommandIntent.DEVICE_INFO, svc.getDeviceSummary())
            }

            CommandIntent.PLAY_YOUTUBE -> {
                val query = parsed.targetEntity?.takeIf { !it.equals("YouTube", ignoreCase = true) }.orEmpty()
                val outcome = if (query.isBlank()) {
                    youTubeService.openYouTube()
                } else {
                    youTubeService.searchYouTube(query)
                }
                when (outcome) {
                    is YouTubeActionOutcome.Opened -> {
                        contextManager?.recordExecutedAction(CommandIntent.PLAY_YOUTUBE, "YouTube", query)
                        CommandExecutionResult.ExecutedNatively(CommandIntent.PLAY_YOUTUBE, outcome.summary)
                    }
                    is YouTubeActionOutcome.Failed ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.PLAY_YOUTUBE,
                            outcome.reason,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.PLAY_MUSIC, CommandIntent.MEDIA_PLAY -> {
                if (parsed.targetEntity.equals("YouTubeMusic", ignoreCase = true)) {
                    when (val yt = youTubeService.openYouTubeMusic()) {
                        is YouTubeActionOutcome.Opened -> {
                            contextManager?.recordExecutedAction(CommandIntent.MEDIA_PLAY, "YouTubeMusic")
                            CommandExecutionResult.ExecutedNatively(CommandIntent.MEDIA_PLAY, yt.summary)
                        }
                        is YouTubeActionOutcome.Failed ->
                            executeMedia(parsed.intent, MediaAction.PLAY)
                    }
                } else {
                    executeMedia(parsed.intent, MediaAction.PLAY)
                }
            }

            CommandIntent.MEDIA_PAUSE -> executeMedia(parsed.intent, MediaAction.PAUSE)
            CommandIntent.MEDIA_NEXT, CommandIntent.NEXT_TRACK -> executeMedia(parsed.intent, MediaAction.NEXT)
            CommandIntent.MEDIA_PREVIOUS, CommandIntent.PREVIOUS_TRACK -> executeMedia(parsed.intent, MediaAction.PREVIOUS)
            CommandIntent.VOLUME_CONTROL -> {
                val lower = parsed.rawInput.lowercase()
                val streamTarget = when {
                    parsed.targetEntity.equals("RINGTONE", true) || lower.contains("ringtone") -> AudioStreamTarget.RINGTONE
                    parsed.targetEntity.equals("NOTIFICATION", true) || lower.contains("notification") -> AudioStreamTarget.NOTIFICATION
                    else -> AudioStreamTarget.MEDIA
                }
                val pct = parsed.messageBody?.toIntOrNull()
                if (pct != null) {
                    when (val outcome = mediaControlService.setStreamVolumePercent(streamTarget, pct)) {
                        is MediaControlOutcome.Executed -> {
                            contextManager?.recordExecutedAction(CommandIntent.VOLUME_CONTROL, streamTarget.label)
                            CommandExecutionResult.ExecutedNatively(CommandIntent.VOLUME_CONTROL, outcome.message)
                        }
                        is MediaControlOutcome.Failed ->
                            CommandExecutionResult.UnsupportedInPhase1(CommandIntent.VOLUME_CONTROL, outcome.reason, CommandActionStatus.UNSUPPORTED)
                    }
                } else {
                    val action = when {
                        lower.contains("unmute") -> MediaAction.VOLUME_UNMUTE
                        lower.contains("full") || lower.contains("max") -> MediaAction.VOLUME_FULL
                        lower.contains("mute") -> MediaAction.VOLUME_MUTE
                        lower.contains("down") || lower.contains("kam") || lower.contains("low") -> MediaAction.VOLUME_DOWN
                        else -> MediaAction.VOLUME_UP
                    }
                    when (val outcome = mediaControlService.execute(action, streamTarget)) {
                        is MediaControlOutcome.Executed -> {
                            contextManager?.recordExecutedAction(CommandIntent.VOLUME_CONTROL, streamTarget.label)
                            CommandExecutionResult.ExecutedNatively(CommandIntent.VOLUME_CONTROL, outcome.message)
                        }
                        is MediaControlOutcome.Failed ->
                            CommandExecutionResult.UnsupportedInPhase1(CommandIntent.VOLUME_CONTROL, outcome.reason, CommandActionStatus.UNSUPPORTED)
                    }
                }
            }

            CommandIntent.GET_LOCATION -> {
                when (val loc = locationService.getCurrentLocation()) {
                    is LocationLookupResult.Success -> {
                        val coords = String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)
                        val msg = if (!loc.readablePlace.isNullOrBlank()) {
                            "Aapki current location: ${loc.readablePlace} ($coords)."
                        } else {
                            "Aapki current location coordinates: $coords."
                        }
                        CommandExecutionResult.ExecutedNatively(CommandIntent.GET_LOCATION, msg)
                    }
                    is LocationLookupResult.PermissionRequired ->
                        CommandExecutionResult.PermissionRequired(
                            intent = CommandIntent.GET_LOCATION,
                            message = loc.message,
                            permissionDomainName = PermissionDomain.LOCATION.name
                        )
                    is LocationLookupResult.Unavailable ->
                        CommandExecutionResult.UnsupportedInPhase1(
                            CommandIntent.GET_LOCATION,
                            loc.message,
                            CommandActionStatus.UNSUPPORTED
                        )
                }
            }

            CommandIntent.READ_NOTIFICATIONS -> {
                if (!notificationAccessManager.isNotificationAccessEnabled()) {
                    CommandExecutionResult.PermissionRequired(
                        intent = CommandIntent.READ_NOTIFICATIONS,
                        message = "Notification access enable nahi hai. Permissions Center → Notification Access me setup karo.",
                        permissionDomainName = PermissionDomain.NOTIFICATIONS.name
                    )
                } else {
                    val items = notificationAccessManager.readCurrentNotifications()
                    val msg = if (items.isEmpty()) {
                        "Abhi koi active readable notification nahi hai."
                    } else {
                        "Recent notifications:\n" + items.joinToString("\n") { "• ${it.title}: ${it.preview}" }
                    }
                    CommandExecutionResult.ExecutedNatively(CommandIntent.READ_NOTIFICATIONS, msg)
                }
            }

            CommandIntent.SEND_WHATSAPP_MESSAGE, CommandIntent.SEND_MESSAGE -> {
                val opened = appLauncherService.openWhatsAppCompose(
                    recipientName = parsed.targetEntity,
                    messageText = parsed.messageBody
                )
                if (opened) {
                    val target = parsed.targetEntity?.takeIf { it.isNotBlank() } ?: "selected app"
                    CommandExecutionResult.ExecutedNatively(
                        parsed.intent,
                        "$target ke liye compose screen open kar diya hai. Final send aap khud tap karke confirm kar sakte ho."
                    )
                } else {
                    CommandExecutionResult.UnsupportedInPhase1(
                        parsed.intent,
                        "Message compose karne ke liye supported app nahi mila.",
                        CommandActionStatus.UNSUPPORTED
                    )
                }
            }

            CommandIntent.BACK,
            CommandIntent.NAVIGATE_FORWARD,
            CommandIntent.HOME,
            CommandIntent.RECENTS,
            CommandIntent.SCREEN_SCROLL,
            CommandIntent.SCROLL_TO_EDGE,
            CommandIntent.SCREEN_SWIPE,
            CommandIntent.SCREEN_TAP,
            CommandIntent.LONG_PRESS,
            CommandIntent.FOCUS_FIELD,
            CommandIntent.SELECT_ELEMENT,
            CommandIntent.TYPE_TEXT,
            CommandIntent.SCREEN_ACTION -> executeAccessibilityCommand(parsed)

            CommandIntent.CLOSE_SUPPORTED_APP -> {
                CommandExecutionResult.UnsupportedInPhase1(
                    intent = parsed.intent,
                    message = "Ye command abhi available nahi hai.",
                    actionStatus = CommandActionStatus.UNSUPPORTED
                )
            }
            CommandIntent.PHONE_ACTION -> {
                CommandExecutionResult.UnsupportedInPhase1(
                    intent = parsed.intent,
                    message = "I can't perform that action on this device.",
                    actionStatus = CommandActionStatus.NEEDS_PERMISSION
                )
            }

            else -> CommandExecutionResult.HandledByAI(parsed.intent)
        }
    }

    private fun executeCustomCommand(parsed: ParsedCommand): CommandExecutionResult {
        val cmdId = parsed.targetEntity
        val cmd = customCommandService?.commands?.value?.firstOrNull { it.id == cmdId }
            ?: customCommandService?.matchCommand(parsed.rawInput)
            ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)

        return when (cmd.actionType) {
            CustomCommandActionType.OPEN_STUDY_MODE -> {
                studyModeService?.startSession(
                    subject = cmd.actionPayload.ifBlank { "Focused Study" },
                    topic = "Deep Focus Session",
                    durationMinutes = cmd.studyDurationMinutes,
                    focusMode = true
                )
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.RUN_CUSTOM_COMMAND,
                    message = "Study time! ${cmd.studyDurationMinutes}-minute Focus Study session start kar diya hai.",
                    navigationRoute = "study_mode"
                )
            }

            CustomCommandActionType.OPEN_CODING_MODE -> {
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.RUN_CUSTOM_COMMAND,
                    message = "Coding Mode ready hai!",
                    navigationRoute = "coding_mode"
                )
            }

            CustomCommandActionType.SHOW_TOMORROW_PLAN -> {
                val reminders = reminderService?.reminders?.value.orEmpty()
                val plan = routineService?.buildPlanSummary(forTomorrow = true, reminders = reminders).orEmpty()
                val warmNote = cmd.actionPayload.ifBlank { "Good night! Kal ke liye sab ready hai." }
                CommandExecutionResult.ExecutedNatively(
                    intent = CommandIntent.RUN_CUSTOM_COMMAND,
                    message = "$warmNote\n\n$plan"
                )
            }

            CustomCommandActionType.RUN_ROUTINE -> {
                val targetRoutine = routineService?.routines?.value?.firstOrNull {
                    it.name.equals(cmd.actionPayload, ignoreCase = true) ||
                        it.id == cmd.actionPayload
                }
                if (targetRoutine != null) {
                    when (val outcome = routineService.executeRoutine(targetRoutine)) {
                        is RoutineRunOutcome.OpenStudyMode ->
                            CommandExecutionResult.ExecutedNatively(
                                CommandIntent.RUN_CUSTOM_COMMAND,
                                outcome.message,
                                navigationRoute = "study_mode"
                            )
                        is RoutineRunOutcome.OpenCodingMode ->
                            CommandExecutionResult.ExecutedNatively(
                                CommandIntent.RUN_CUSTOM_COMMAND,
                                outcome.message,
                                navigationRoute = "coding_mode"
                            )
                        is RoutineRunOutcome.SpeakOrNotify ->
                            CommandExecutionResult.ExecutedNatively(
                                CommandIntent.RUN_CUSTOM_COMMAND,
                                outcome.message
                            )
                        is RoutineRunOutcome.AndroidAppVersionOnly ->
                            CommandExecutionResult.UnsupportedInPhase1(
                                CommandIntent.RUN_CUSTOM_COMMAND,
                                outcome.message
                            )
                    }
                } else {
                    CommandExecutionResult.ExecutedNatively(
                        CommandIntent.RUN_CUSTOM_COMMAND,
                        "Custom routine '${cmd.actionPayload}' nahi mila. Routines me add kar sakte ho.",
                        navigationRoute = "routines"
                    )
                }
            }

            CustomCommandActionType.SEND_PROMPT -> {
                CommandExecutionResult.HandledByAI(
                    intent = CommandIntent.GENERAL_CHAT,
                    enrichedPrompt = cmd.actionPayload.ifBlank { parsed.rawInput }
                )
            }
        }
    }

    private fun executeMedia(intent: CommandIntent, action: MediaAction): CommandExecutionResult {
        return when (val outcome = mediaControlService.execute(action)) {
            is MediaControlOutcome.Executed -> {
                contextManager?.recordExecutedAction(intent, "Media")
                CommandExecutionResult.ExecutedNatively(intent, outcome.message)
            }
            is MediaControlOutcome.Failed ->
                CommandExecutionResult.UnsupportedInPhase1(intent, outcome.reason, CommandActionStatus.UNSUPPORTED)
        }
    }

    private fun executeAccessibilityCommand(parsed: ParsedCommand): CommandExecutionResult {
        if (!permissionManager.isAccessibilityServiceEnabled()) {
            return CommandExecutionResult.PermissionRequired(
                intent = parsed.intent,
                message = "Accessibility permission enable karni hogi. Settings se Mikasa Accessibility ON karo.",
                permissionDomainName = PermissionDomain.ACCESSIBILITY.name
            )
        }

        val service = MikasaAccessibilityService.getInstance()
            ?: return CommandExecutionResult.PermissionRequired(
                intent = parsed.intent,
                message = "Accessibility permission enable karni hogi. Settings se Mikasa Accessibility ON karo.",
                permissionDomainName = PermissionDomain.ACCESSIBILITY.name
            )

        val ok = when (parsed.intent) {
            CommandIntent.BACK -> service.performBackAction()
            CommandIntent.NAVIGATE_FORWARD -> service.performForwardAction()
            CommandIntent.HOME -> service.performHomeAction()
            CommandIntent.RECENTS -> service.performRecentsAction()
            CommandIntent.SCREEN_SCROLL -> {
                val up = parsed.rawInput.lowercase().let { it.contains("up") || it.contains("upar") }
                service.performScroll(forward = !up)
            }
            CommandIntent.SCROLL_TO_EDGE -> {
                val toBottom = !parsed.targetEntity.equals("TOP", ignoreCase = true)
                service.performScrollToEdge(toBottom)
            }
            CommandIntent.SCREEN_SWIPE -> {
                val lower = parsed.rawInput.lowercase()
                val direction = when {
                    lower.contains("up") || lower.contains("upar") -> SwipeDirection.UP
                    lower.contains("left") || lower.contains("baaye") -> SwipeDirection.LEFT
                    lower.contains("right") || lower.contains("daaye") -> SwipeDirection.RIGHT
                    else -> SwipeDirection.DOWN
                }
                service.performSwipe(direction)
            }
            CommandIntent.SCREEN_TAP -> service.performTapByText(parsed.targetEntity.orEmpty())
            CommandIntent.LONG_PRESS -> service.performLongPressByText(parsed.targetEntity.orEmpty())
            CommandIntent.FOCUS_FIELD -> service.performFocusTextField(parsed.targetEntity)
            CommandIntent.SELECT_ELEMENT -> service.performSelectElement(parsed.targetEntity.orEmpty())
            CommandIntent.TYPE_TEXT -> service.performTypeText(parsed.messageBody.orEmpty(), parsed.targetEntity)
            CommandIntent.SCREEN_ACTION -> {
                val labels = service.readVisibleScreenSummary()
                if (labels.isNotEmpty()) {
                    return CommandExecutionResult.ExecutedNatively(
                        CommandIntent.SCREEN_ACTION,
                        "Screen par visible labels: ${labels.joinToString(", ")}"
                    )
                }
                false
            }
            else -> false
        }

        return if (ok) {
            contextManager?.recordExecutedAction(parsed.intent, "Accessibility")
            CommandExecutionResult.ExecutedNatively(
                parsed.intent,
                "${parsed.intent.displayLabel} action perform kar diya."
            )
        } else {
            CommandExecutionResult.UnsupportedInPhase1(
                parsed.intent,
                "Ye screen action abhi perform nahi ho paya.",
                CommandActionStatus.UNSUPPORTED
            )
        }
    }

    private companion object {
        val phoneAndDeviceControlIntents = setOf(
            CommandIntent.OPEN_APP,
            CommandIntent.OPEN_WHATSAPP,
            CommandIntent.OPEN_INSTAGRAM,
            CommandIntent.OPEN_SETTINGS,
            CommandIntent.OPEN_MAPS,
            CommandIntent.OPEN_DIALER,
            CommandIntent.OPEN_MESSAGING,
            CommandIntent.PHONE_CALL,
            CommandIntent.SEND_MESSAGE,
            CommandIntent.SEND_WHATSAPP_MESSAGE,
            CommandIntent.FLASHLIGHT_ON,
            CommandIntent.FLASHLIGHT_OFF,
            CommandIntent.BRIGHTNESS_UP,
            CommandIntent.BRIGHTNESS_DOWN,
            CommandIntent.SCREEN_SWIPE,
            CommandIntent.SCREEN_SCROLL,
            CommandIntent.SCREEN_TAP,
            CommandIntent.LONG_PRESS,
            CommandIntent.FOCUS_FIELD,
            CommandIntent.SELECT_ELEMENT,
            CommandIntent.TYPE_TEXT,
            CommandIntent.BACK,
            CommandIntent.HOME,
            CommandIntent.RECENTS
        )

        val mediaControlIntents = setOf(
            CommandIntent.PLAY_MUSIC,
            CommandIntent.MEDIA_PLAY,
            CommandIntent.MEDIA_PAUSE,
            CommandIntent.MEDIA_NEXT,
            CommandIntent.MEDIA_PREVIOUS,
            CommandIntent.NEXT_TRACK,
            CommandIntent.PREVIOUS_TRACK,
            CommandIntent.VOLUME_CONTROL
        )
    }
}
