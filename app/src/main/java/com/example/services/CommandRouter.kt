package com.example.services

import com.example.domain.commands.CommandExecutor
import com.example.types.CommandActionStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.ParsedCommand
import com.example.types.StructuredCommandPayload
import com.example.utils.Constants
import org.json.JSONObject

class IntentParser {
    private val wakePrefixRegex = Regex("""(?i)^(?:hey\s+mikasa|ok\s+mikasa|mikasa|hey\s+sara|ok\s+sara|sara)[,:\s]+""")
    private val openAppRegex = Regex("""(?i)(?:open|launch|kholo)\s+([a-zA-Z0-9\s._-]{2,35})""")
    private val youtubeSearchRegex = Regex("""(?i)(?:search youtube for|youtube par search karo|youtube search)\s+(.+)""")
    private val longPressRegex = Regex("""(?i)(?:long\s*press(?:\s+on)?|press\s+and\s+hold(?:\s+on)?|hold\s+on)\s+(.+)""")
    private val tapRegex = Regex("""(?i)(?:tap on|click on|click|tap|press)\s+(.+)""")
    private val focusRegex = Regex("""(?i)(?:focus(?:\s+on)?(?:\s+field)?|focus text\s*field)\s*(.*)""")
    private val selectRegex = Regex("""(?i)^(?:select|choose)\s+(.+)""")
    private val typeRegex = Regex("""(?i)(?:type|likho)\s+(.+)""")
    private val brightnessPercentRegex = Regex("""(?i)(?:set|adjust|increase|decrease|change|make)?\s*brightness\s*(?:to|at|karo|set)?\s*(\d{1,3})\s*(?:%|percent)?""")
    private val volumePercentRegex = Regex("""(?i)(?:set|adjust|change)?\s*(?:media|ringtone|notification)?\s*volume\s*(?:to|at)?\s*(\d{1,3})\s*(?:%|percent)?""")
    private val whatsappMsgRegex = Regex("""(?i)whatsapp\s+(?:par|on|to)?\s*([a-zA-Z]+)?\s*(?:ko|to)?\s*(?:message|msg|bol|bhejo|send)\s*(.*)""")
    private val callNamePrefixRegex = Regex("""(?i)^(?:call|dial|phone call)\s+(.+)""")
    private val callNameHindiRegex = Regex("""(?i)^(.+?)\s+ko\s+(?:call|phone)(?:\s+karo|\s+laga|\s+lagao)?$""")

    fun parse(rawInput: String): ParsedCommand {
        val original = rawInput.trim()

        // Allow direct structured JSON payloads if supplied by Gemini tool/intent parser
        parseStructuredJson(original)?.let { return it }

        val stripped = original.replace(wakePrefixRegex, "").trim()
        val text = if (stripped.isNotBlank()) stripped else original
        val lower = text.lowercase()

        return when {
            matchesAny(lower, "close youtube", "close instagram", "close whatsapp", "close app", "app band karo") ->
                ParsedCommand(CommandIntent.CLOSE_SUPPORTED_APP, text, null, null, 0.9f)

            matchesAny(
                lower,
                "turn on wake word", "enable wake word", "wake word on", "hey mikasa on",
                "turn off wake word", "disable wake word", "wake word off", "hey mikasa off"
            ) -> {
                val enable = !matchesAny(lower, "off", "disable", "band")
                ParsedCommand(
                    intent = CommandIntent.WAKE_WORD_CONTROL,
                    rawInput = text,
                    targetEntity = if (enable) "ON" else "OFF",
                    confidence = 0.94f,
                    structuredPayload = StructuredCommandPayload(
                        intent = "WAKE_WORD",
                        value = if (enable) "ON" else "OFF"
                    )
                )
            }

            matchesAny(lower, "open settings", "settings kholo", "phone settings") ->
                ParsedCommand(CommandIntent.OPEN_SETTINGS, text, "Settings", null, 0.95f)

            matchesAny(lower, "open maps", "maps kholo", "google maps") ->
                ParsedCommand(CommandIntent.OPEN_MAPS, text, "Maps", null, 0.94f)

            matchesAny(lower, "open dialer", "open phone app", "dialer kholo", "phone kholo") ->
                ParsedCommand(CommandIntent.OPEN_DIALER, text, "Dialer", null, 0.94f)

            matchesAny(lower, "open messages", "open sms", "messages kholo", "messaging kholo") ->
                ParsedCommand(CommandIntent.OPEN_MESSAGING, text, "Messages", null, 0.93f)

            matchesAny(lower, "open instagram", "instagram kholo", "insta kholo", "launch instagram", "instagram open karo") ->
                ParsedCommand(CommandIntent.OPEN_INSTAGRAM, text, "Instagram", null, 0.95f)

            matchesAny(lower, "whatsapp", "watsapp") &&
                matchesAny(lower, "send", "bhej", "message", "msg", "bol") -> {
                val match = whatsappMsgRegex.find(text)
                val recipient = match?.groupValues?.getOrNull(1)?.trim()?.takeIf {
                    it.isNotBlank() && !it.equals("par", true) && !it.equals("ko", true)
                }
                val body = match?.groupValues?.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() } ?: text
                ParsedCommand(CommandIntent.SEND_WHATSAPP_MESSAGE, text, recipient, body, 0.93f)
            }

            matchesAny(lower, "open whatsapp", "whatsapp kholo", "whatsapp open karo") ->
                ParsedCommand(CommandIntent.OPEN_WHATSAPP, text, "WhatsApp", null, 0.95f)

            youtubeSearchRegex.containsMatchIn(text) -> {
                val q = youtubeSearchRegex.find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                ParsedCommand(CommandIntent.PLAY_YOUTUBE, text, q, null, 0.94f)
            }

            matchesAny(lower, "open youtube", "youtube kholo", "launch youtube", "youtube open", "play this video") ->
                ParsedCommand(
                    CommandIntent.PLAY_YOUTUBE,
                    text,
                    "YouTube",
                    null,
                    0.94f,
                    StructuredCommandPayload(intent = "OPEN_APP", appName = "YouTube")
                )

            // Phase 4 Hardware & Device Controls
            matchesAny(
                lower,
                "turn on flashlight", "turn on the flashlight", "switch on flashlight",
                "turn on torch", "switch on torch",
                "flashlight on", "torch on", "flashlight jalao", "torch jalao", "flash on",
                "flashlight chalu", "torch chalu"
            ) ->
                ParsedCommand(
                    CommandIntent.FLASHLIGHT_ON,
                    text,
                    "Flashlight",
                    null,
                    0.95f,
                    StructuredCommandPayload(intent = "FLASHLIGHT", value = "ON")
                )

            matchesAny(
                lower,
                "turn off flashlight", "turn off the flashlight", "switch off flashlight",
                "turn off torch", "switch off torch",
                "flashlight off", "torch off", "flashlight band", "torch band", "flash off",
                "flashlight bujhao"
            ) ->
                ParsedCommand(
                    CommandIntent.FLASHLIGHT_OFF,
                    text,
                    "Flashlight",
                    null,
                    0.95f,
                    StructuredCommandPayload(intent = "FLASHLIGHT", value = "OFF")
                )

            brightnessPercentRegex.containsMatchIn(text) -> {
                val pct = brightnessPercentRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(5, 100)
                ParsedCommand(
                    CommandIntent.BRIGHTNESS_SET,
                    text,
                    pct?.toString(),
                    null,
                    0.95f,
                    StructuredCommandPayload(intent = "BRIGHTNESS", value = pct?.toString())
                )
            }

            matchesAny(lower, "current brightness", "read brightness", "brightness kitni", "what is brightness") ->
                ParsedCommand(CommandIntent.BRIGHTNESS_SET, text, "READ", null, 0.93f)

            matchesAny(
                lower,
                "brightness up", "brightness badha", "brightness badhao", "brightness high",
                "increase brightness", "brightness full", "screen bright"
            ) ->
                ParsedCommand(
                    CommandIntent.BRIGHTNESS_UP,
                    text,
                    "Brightness",
                    null,
                    0.94f,
                    StructuredCommandPayload(intent = "BRIGHTNESS", value = "UP")
                )

            matchesAny(
                lower,
                "brightness down", "brightness kam", "brightness low",
                "decrease brightness", "dim screen", "brightness thodi kam"
            ) ->
                ParsedCommand(
                    CommandIntent.BRIGHTNESS_DOWN,
                    text,
                    "Brightness",
                    null,
                    0.94f,
                    StructuredCommandPayload(intent = "BRIGHTNESS", value = "DOWN")
                )

            matchesAny(
                lower,
                "open quick settings", "quick settings panel", "quick settings", "show quick settings"
            ) ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "QUICK_SETTINGS_PANEL", null, 0.94f)

            matchesAny(
                lower,
                "open notification shade", "notification shade", "notification panel", "pull down notifications"
            ) ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "NOTIFICATION_SHADE", null, 0.94f)

            matchesAny(
                lower,
                "open wifi settings", "wifi settings", "wifi panel", "internet panel", "internet settings"
            ) ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "INTERNET_PANEL", null, 0.93f)

            matchesAny(lower, "bluetooth settings", "open bluetooth settings") ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "BLUETOOTH_SETTINGS", null, 0.93f)

            matchesAny(lower, "location settings", "open location settings") ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "LOCATION_SETTINGS", null, 0.93f)

            matchesAny(lower, "airplane mode settings", "open airplane settings") ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "AIRPLANE_SETTINGS", null, 0.93f)

            matchesAny(lower, "volume panel", "open volume panel") ->
                ParsedCommand(CommandIntent.QUICK_SETTINGS, text, "VOLUME_PANEL", null, 0.93f)

            matchesAny(
                lower,
                "wifi connected", "wi-fi connected", "internet connected", "internet chal raha",
                "network status", "network info", "wifi status", "internet check", "mobile data status",
                "wifi hai", "internet hai", "network type", "mobile network"
            ) ->
                ParsedCommand(CommandIntent.NETWORK_INFO, text, "Network", null, 0.93f)

            matchesAny(lower, "storage info", "internal storage", "how much storage", "storage kitna", "available space", "free storage", "phone storage") ||
                (lower.contains("storage") && matchesAny(lower, "check", "batao", "kitna", "how much", "left", "free", "used", "space")) ->
                ParsedCommand(CommandIntent.STORAGE_INFO, text, "Storage", null, 0.93f)

            matchesAny(lower, "battery kitni", "battery status", "battery level", "battery percentage", "charge kitna", "battery health", "battery temperature") ||
                (lower.contains("battery") && matchesAny(lower, "check", "batao", "kitna", "how much", "what", "left", "health", "temp", "charging")) ->
                ParsedCommand(CommandIntent.BATTERY_INFO, text, "Battery", null, 0.92f)

            matchesAny(lower, "device info", "phone info", "android version", "phone model", "mere phone ki info", "sdk version", "available ram", "device uptime") ->
                ParsedCommand(CommandIntent.DEVICE_INFO, text, "Device", null, 0.91f)

            matchesAny(lower, "next track", "next song", "agla gana", "agla gaana", "skip song", "next music") ->
                ParsedCommand(CommandIntent.MEDIA_NEXT, text, null, null, 0.93f)

            matchesAny(lower, "previous track", "previous song", "pichla gana", "pichla gaana", "prev song") ->
                ParsedCommand(CommandIntent.MEDIA_PREVIOUS, text, null, null, 0.93f)

            matchesAny(lower, "pause music", "music pause karo", "pause song", "gaana roko", "pause karo") ->
                ParsedCommand(CommandIntent.MEDIA_PAUSE, text, null, null, 0.93f)

            matchesAny(
                lower,
                "play music", "play my music", "play song", "gana chalao", "gana bajao",
                "music chalao", "spotify chalao"
            ) || (lower.startsWith("play ") && matchesAny(lower, "song", "songs", "music", "track")) ->
                ParsedCommand(CommandIntent.MEDIA_PLAY, text, "Music", null, 0.9f)

            volumePercentRegex.containsMatchIn(text) -> {
                val pct = volumePercentRegex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100)
                val stream = when {
                    lower.contains("ringtone") || lower.contains("ring") -> "RINGTONE"
                    lower.contains("notification") -> "NOTIFICATION"
                    else -> "MEDIA"
                }
                ParsedCommand(CommandIntent.VOLUME_CONTROL, text, stream, pct?.toString(), 0.94f)
            }

            matchesAny(
                lower,
                "volume up", "volume down", "mute volume", "unmute volume", "unmute", "mute media",
                "mute ringtone", "unmute ringtone", "mute notification", "unmute notification",
                "ringtone volume", "notification volume", "media volume",
                "awaaz badhao", "awaaz kam karo", "volume badhao", "volume kam",
                "volume full", "full volume", "increase volume", "decrease volume", "awaaz full"
            ) -> {
                val stream = when {
                    lower.contains("ringtone") || lower.contains("ring") -> "RINGTONE"
                    lower.contains("notification") -> "NOTIFICATION"
                    else -> "MEDIA"
                }
                ParsedCommand(CommandIntent.VOLUME_CONTROL, text, stream, null, 0.92f)
            }

            matchesAny(lower, "my location", "current location", "mera location", "meri location batao", "kahan hu", "gps location") ->
                ParsedCommand(CommandIntent.GET_LOCATION, text, "Location", null, 0.93f)

            matchesAny(lower, "read notifications", "notifications padho", "check notifications") ->
                ParsedCommand(CommandIntent.READ_NOTIFICATIONS, text, null, null, 0.9f)

            matchesAny(lower, "recent apps", "show recents", "open recents", "app switcher", "recents kholo", "recent apps dikhao") ||
                lower == "recents" ->
                ParsedCommand(
                    CommandIntent.RECENTS,
                    text,
                    null,
                    null,
                    0.93f,
                    StructuredCommandPayload(intent = "RECENTS")
                )

            matchesAny(lower, "go forward", "navigate forward") ->
                ParsedCommand(CommandIntent.NAVIGATE_FORWARD, text, null, null, 0.91f)

            matchesAny(lower, "go back", "back karo", "back jao", "navigate back") ->
                ParsedCommand(CommandIntent.BACK, text, null, null, 0.9f)

            matchesAny(lower, "go home", "home screen", "home jao") ->
                ParsedCommand(CommandIntent.HOME, text, null, null, 0.9f)

            matchesAny(
                lower,
                "go to the bottom", "go to bottom", "scroll to the bottom", "scroll to bottom",
                "neeche tak scroll"
            ) ->
                ParsedCommand(CommandIntent.SCROLL_TO_EDGE, text, "BOTTOM", null, 0.93f)

            matchesAny(
                lower,
                "go to the top", "go to top", "scroll to the top", "scroll to top",
                "upar tak scroll"
            ) ->
                ParsedCommand(CommandIntent.SCROLL_TO_EDGE, text, "TOP", null, 0.93f)

            matchesAny(
                lower,
                "swipe up", "swipe down", "swipe left", "swipe right",
                "neeche swipe", "upar swipe", "left swipe", "right swipe", "swipe karo"
            ) ->
                ParsedCommand(CommandIntent.SCREEN_SWIPE, text, null, null, 0.92f)

            matchesAny(lower, "scroll down", "scroll up", "neeche scroll", "upar scroll") ->
                ParsedCommand(CommandIntent.SCREEN_SCROLL, text, null, null, 0.9f)

            longPressRegex.containsMatchIn(text) -> {
                val target = longPressRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', '?')
                ParsedCommand(
                    CommandIntent.LONG_PRESS,
                    text,
                    target,
                    null,
                    0.88f,
                    StructuredCommandPayload(intent = "LONG_PRESS", target = target)
                )
            }

            matchesAny(lower, "select the first result", "select first result", "click first result", "click the first result", "tap first result") ->
                ParsedCommand(CommandIntent.SCREEN_TAP, text, "first result", null, 0.92f)

            tapRegex.containsMatchIn(text) && !lower.contains("tap on mic") -> {
                val target = tapRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', '?')
                ParsedCommand(CommandIntent.SCREEN_TAP, text, target, null, 0.85f)
            }

            focusRegex.containsMatchIn(text) && matchesAny(lower, "focus") -> {
                val target = focusRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                ParsedCommand(CommandIntent.FOCUS_FIELD, text, target, null, 0.85f)
            }

            selectRegex.containsMatchIn(text) && !matchesAny(lower, "language", "model") -> {
                val target = selectRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', '?')
                ParsedCommand(CommandIntent.SELECT_ELEMENT, text, target, null, 0.83f)
            }

            lower.startsWith("type ") && typeRegex.containsMatchIn(text) -> {
                val body = typeRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
                ParsedCommand(CommandIntent.TYPE_TEXT, text, null, body, 0.85f)
            }

            matchesAny(lower, "read screen", "screen action", "screen par kya hai", "read labels", "find visible content") ->
                ParsedCommand(CommandIntent.SCREEN_ACTION, text, "Screen", null, 0.88f)

            callNameHindiRegex.containsMatchIn(text) -> {
                val target = callNameHindiRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
                ParsedCommand(CommandIntent.PHONE_CALL, text, target, null, 0.91f)
            }

            callNamePrefixRegex.containsMatchIn(text) && !lower.startsWith("call it") -> {
                val target = callNamePrefixRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
                ParsedCommand(CommandIntent.PHONE_CALL, text, target, null, 0.91f)
            }

            matchesAny(lower, "send message", "send sms", "sms bhejo", "text message bhejo") ->
                ParsedCommand(CommandIntent.SEND_MESSAGE, text, "SMS", text, 0.9f)

            // Phase 4 Memory Intents
            matchesAny(lower, "isse yaad rakhna", "ise yaad rakhna", "yaad rakhna", "remember that", "remember this", "memory me save") ->
                ParsedCommand(CommandIntent.SAVE_MEMORY, text, null, text, 0.92f)

            matchesAny(lower, "memory se delete", "delete memory", "forget that", "yaad mat rakh", "bhool jao") ->
                ParsedCommand(CommandIntent.DELETE_MEMORY, text, null, text, 0.9f)

            matchesAny(
                lower,
                "search memory", "memory search", "maine kya save kiya", "show my memories",
                "what do you remember about me", "mere baare me kya yaad", "tumhe kya yaad hai"
            ) ->
                ParsedCommand(CommandIntent.SEARCH_MEMORY, text, null, text, 0.9f)

            // Phase 4 Plan / Reminder / Routine Intents
            matchesAny(lower, "tomorrow plan", "kal ka plan", "kal ka schedule") ->
                ParsedCommand(CommandIntent.SHOW_TOMORROW_PLAN, text, null, null, 0.92f)

            matchesAny(lower, "today plan", "aaj ka plan", "aaj ka schedule", "today's plan") ->
                ParsedCommand(CommandIntent.SHOW_TODAY_PLAN, text, null, null, 0.92f)

            matchesAny(lower, "open study mode", "start study mode", "study mode kholo", "study mode start") ->
                ParsedCommand(CommandIntent.START_STUDY_MODE, text, "Study", null, 0.93f)

            matchesAny(lower, "open coding mode", "start coding mode", "coding mode kholo", "coding mode start") ->
                ParsedCommand(CommandIntent.START_CODING_MODE, text, "Coding", null, 0.93f)

            matchesAny(lower, "set reminder", "create reminder", "remind me", "reminder laga", "alarm laga", "yaad dilana", "yaad dila") ->
                ParsedCommand(CommandIntent.CREATE_REMINDER, text, "Reminder", text, 0.91f)

            matchesAny(lower, "create routine", "routine bana", "setup routine", "automate routine", "phone routine", "device routine", "trigger routine") ->
                ParsedCommand(CommandIntent.CREATE_ROUTINE, text, "Routine", text, 0.88f)

            matchesAny(
                lower,
                "open camera vision", "camera vision", "open live camera",
                "open camera", "camera kholo", "launch camera", "camera open karo"
            ) ->
                ParsedCommand(
                    CommandIntent.OPEN_CAMERA_VISION,
                    text,
                    "Camera Vision",
                    null,
                    0.94f,
                    StructuredCommandPayload(intent = "OPEN_CAMERA_VISION")
                )

            matchesAny(
                lower,
                "what do you see", "is camera me kya hai", "camera me kya hai",
                "camera se dekho", "dekho kya hai", "explain this image", "ye kya dikh raha hai"
            ) || lower == "dekho" || lower.startsWith("dekho ") ||
                lower == "read this" || lower == "read this text" || lower == "ye padho" ->
                ParsedCommand(
                    CommandIntent.ANALYZE_CAMERA,
                    text,
                    "Camera Vision",
                    text,
                    0.93f,
                    StructuredCommandPayload(intent = "ANALYZE_CAMERA", text = text)
                )

            matchesAny(lower, "turn on wifi", "turn off wifi", "bluetooth on") ->
                ParsedCommand(CommandIntent.PHONE_ACTION, text, "Device", null, 0.9f)

            openAppRegex.containsMatchIn(text) -> {
                val appName = openAppRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
                    ?.trimEnd('.', '!', '?')
                    ?.removeSuffix("app")?.trim()
                ParsedCommand(
                    CommandIntent.OPEN_APP,
                    text,
                    appName,
                    null,
                    0.88f,
                    StructuredCommandPayload(intent = "OPEN_APP", appName = appName)
                )
            }

            matchesAny(
                lower,
                "generate image", "generate an image", "create image", "create an image",
                "make image", "make an image", "generate wallpaper", "generate a wallpaper",
                "create wallpaper", "create a wallpaper", "cool wallpaper", "wallpaper banao",
                "image banao", "photo generate", "tasveer banao", "ai image"
            ) || (lower.startsWith("draw ") && !matchesAny(lower, "diagram code", "css")) ->
                ParsedCommand(CommandIntent.GENERATE_IMAGE, text, null, text, 0.9f)

            matchesAny(lower, "write code", "kotlin", "python", "java", "javascript", "typescript", "bug", "debug", "function", "algorithm", "code likho") ->
                ParsedCommand(CommandIntent.CODING_HELP, text, null, null, 0.85f)

            matchesAny(lower, "study", "explain", "samjhao", "exam", "notes", "summarize", "translate") ->
                ParsedCommand(CommandIntent.STUDY_HELP, text, null, null, 0.82f)

            matchesAny(lower, "search this", "search about", "google ", "web search") ->
                ParsedCommand(CommandIntent.SEARCH_WEB, text, null, null, 0.8f)

            else ->
                ParsedCommand(CommandIntent.GENERAL_CHAT, text, null, null, 1.0f)
        }
    }

    /**
     * Parses structured JSON commands such as:
     * {"intent": "OPEN_APP", "appName": "YouTube"}
     */
    fun parseStructuredJson(rawJsonOrFence: String, originalUserInput: String = rawJsonOrFence): ParsedCommand? {
        val cleaned = rawJsonOrFence.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (!cleaned.startsWith("{") || !cleaned.endsWith("}")) return null

        return runCatching {
            val obj = JSONObject(cleaned)
            val intentRaw = obj.optString("intent", "").trim().uppercase()
            if (intentRaw.isBlank()) return null

            val appName = obj.optString("appName", "").trim().ifBlank { null }
            val target = obj.optString("target", "").trim().ifBlank { null }
            val text = obj.optString("text", "").trim().ifBlank { null }
            val direction = obj.optString("direction", "").trim().ifBlank { null }
            val value = obj.optString("value", "").trim().ifBlank { null }

            val payload = StructuredCommandPayload(
                intent = intentRaw,
                appName = appName,
                target = target,
                text = text,
                direction = direction,
                value = value
            )

            val mappedIntent = when (intentRaw) {
                "OPEN_APP" -> CommandIntent.OPEN_APP
                "CLOSE", "CLOSE_APP", "CLOSE_SUPPORTED_APP" -> CommandIntent.CLOSE_SUPPORTED_APP
                "BACK" -> CommandIntent.BACK
                "HOME" -> CommandIntent.HOME
                "RECENTS" -> CommandIntent.RECENTS
                "TAP", "SCREEN_TAP" -> CommandIntent.SCREEN_TAP
                "LONG_PRESS" -> CommandIntent.LONG_PRESS
                "SWIPE", "SCREEN_SWIPE" -> CommandIntent.SCREEN_SWIPE
                "SCROLL", "SCREEN_SCROLL" -> CommandIntent.SCREEN_SCROLL
                "FOCUS", "FOCUS_FIELD" -> CommandIntent.FOCUS_FIELD
                "SELECT", "SELECT_ELEMENT" -> CommandIntent.SELECT_ELEMENT
                "TYPE_TEXT" -> CommandIntent.TYPE_TEXT
                "READ_SCREEN", "SCREEN_ACTION" -> CommandIntent.SCREEN_ACTION
                "VOLUME", "VOLUME_CONTROL" -> CommandIntent.VOLUME_CONTROL
                "BRIGHTNESS" -> if (value.equals("DOWN", true) || direction.equals("DOWN", true)) {
                    CommandIntent.BRIGHTNESS_DOWN
                } else {
                    CommandIntent.BRIGHTNESS_UP
                }
                "FLASHLIGHT" -> if (value.equals("OFF", true)) {
                    CommandIntent.FLASHLIGHT_OFF
                } else {
                    CommandIntent.FLASHLIGHT_ON
                }
                "MEDIA" -> when (value?.uppercase()) {
                    "PAUSE" -> CommandIntent.MEDIA_PAUSE
                    "NEXT" -> CommandIntent.MEDIA_NEXT
                    "PREVIOUS", "PREV" -> CommandIntent.MEDIA_PREVIOUS
                    else -> CommandIntent.MEDIA_PLAY
                }
                "WAKE_WORD", "WAKE_WORD_CONTROL" -> CommandIntent.WAKE_WORD_CONTROL
                "OPEN_CAMERA_VISION", "CAMERA_VISION" -> CommandIntent.OPEN_CAMERA_VISION
                "ANALYZE_CAMERA" -> CommandIntent.ANALYZE_CAMERA
                "GENERAL_CHAT" -> CommandIntent.GENERAL_CHAT
                else -> runCatching { CommandIntent.valueOf(intentRaw) }.getOrNull() ?: return null
            }

            val resolvedRaw = when {
                mappedIntent == CommandIntent.SCREEN_SWIPE && !direction.isNullOrBlank() -> "swipe ${direction.lowercase()}"
                mappedIntent == CommandIntent.SCREEN_SCROLL && !direction.isNullOrBlank() -> "scroll ${direction.lowercase()}"
                mappedIntent == CommandIntent.VOLUME_CONTROL && !value.isNullOrBlank() -> "volume ${value.lowercase()}"
                else -> originalUserInput
            }

            ParsedCommand(
                intent = mappedIntent,
                rawInput = resolvedRaw,
                targetEntity = appName ?: target ?: value,
                messageBody = text,
                confidence = 0.96f,
                structuredPayload = payload
            )
        }.getOrNull()
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { text.contains(it) }
    }
}

class ActionExecutor {
    fun execute(parsed: ParsedCommand): CommandExecutionResult {
        return if (parsed.intent.requiresNativePhase2) {
            val status = if (parsed.intent.requiresAndroidPermission) {
                CommandActionStatus.NEEDS_PERMISSION
            } else {
                CommandActionStatus.UNSUPPORTED
            }
            CommandExecutionResult.UnsupportedInPhase1(
                intent = parsed.intent,
                message = Constants.UNSUPPORTED_COMMAND_MESSAGE,
                actionStatus = status
            )
        } else {
            CommandExecutionResult.HandledByAI(
                intent = parsed.intent,
                actionStatus = CommandActionStatus.SUPPORTED
            )
        }
    }
}

class CommandRouter(
    private val intentParser: IntentParser = IntentParser(),
    private val actionExecutor: ActionExecutor = ActionExecutor(),
    private val commandExecutor: CommandExecutor? = null,
    private val customCommandService: CustomCommandService? = null,
    private val contextManager: ContextManager? = null
) {
    fun route(userInput: String): CommandExecutionResult {
        val parsed = resolveParsedCommand(userInput)
        return actionExecutor.execute(parsed)
    }

    suspend fun routeAndExecute(
        userInput: String,
        bypassConfirmation: Boolean = false
    ): CommandExecutionResult {
        val compoundResult = tryRouteAndExecuteCompound(userInput, bypassConfirmation)
        if (compoundResult != null) return compoundResult

        val parsed = resolveParsedCommand(userInput)
        return commandExecutor?.execute(parsed, bypassConfirmation)
            ?: actionExecutor.execute(parsed)
    }

    private suspend fun tryRouteAndExecuteCompound(
        userInput: String,
        bypassConfirmation: Boolean
    ): CommandExecutionResult? {
        val trimmed = userInput.trim()
        if (trimmed.startsWith("{") || trimmed.contains("```")) return null
        val clauses = trimmed
            .split(Regex("""\s+(?:aur|and|then)\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim().trimEnd('.', '!', '?') }
            .filter { it.isNotBlank() }
        if (clauses.size < 2) return null

        val aiFallbackIntents = setOf(
            CommandIntent.GENERAL_CHAT,
            CommandIntent.STUDY_HELP,
            CommandIntent.CODING_HELP,
            CommandIntent.SEARCH_WEB,
            CommandIntent.GENERATE_IMAGE
        )
        val parsedClauses = clauses.map { resolveParsedCommand(it) }
        val actionableCount = parsedClauses.count { it.intent !in aiFallbackIntents }
        if (actionableCount < 2 || actionableCount != parsedClauses.size) return null

        val messages = mutableListOf<String>()
        var lastNavRoute: String? = null
        var firstIntent = parsedClauses.first().intent
        for (clause in clauses) {
            val resolved = resolveParsedCommand(clause)
            val result = commandExecutor?.execute(resolved, bypassConfirmation)
                ?: actionExecutor.execute(resolved)
            when (result) {
                is CommandExecutionResult.ExecutedNatively -> {
                    messages.add(result.message)
                    if (result.navigationRoute != null) lastNavRoute = result.navigationRoute
                }
                is CommandExecutionResult.ConfirmationRequired -> {
                    return if (messages.isEmpty()) result else result.copy(
                        promptMessage = "${messages.joinToString(" ")} ${result.promptMessage}"
                    )
                }
                is CommandExecutionResult.PermissionRequired -> {
                    return if (messages.isEmpty()) result else result.copy(
                        message = "${messages.joinToString(" ")} ${result.message}"
                    )
                }
                is CommandExecutionResult.UnsupportedInPhase1 -> {
                    messages.add(result.message)
                }
                is CommandExecutionResult.HandledByAI -> Unit
            }
        }
        return CommandExecutionResult.ExecutedNatively(
            intent = firstIntent,
            message = messages.joinToString(" "),
            navigationRoute = lastNavRoute
        )
    }

    suspend fun executeStructuredJson(
        jsonPayload: String,
        originalUserInput: String = jsonPayload,
        bypassConfirmation: Boolean = false
    ): CommandExecutionResult {
        val parsed = intentParser.parseStructuredJson(jsonPayload, originalUserInput)
            ?: return CommandExecutionResult.HandledByAI(CommandIntent.GENERAL_CHAT)
        return commandExecutor?.execute(parsed, bypassConfirmation)
            ?: actionExecutor.execute(parsed)
    }

    suspend fun executeParsed(
        parsed: ParsedCommand,
        bypassConfirmation: Boolean = true
    ): CommandExecutionResult {
        return commandExecutor?.execute(parsed, bypassConfirmation)
            ?: actionExecutor.execute(parsed)
    }

    private fun resolveParsedCommand(userInput: String): ParsedCommand {
        // 1. Check if user is answering a multi-app disambiguation prompt
        val pendingAppChoice = contextManager?.resolvePendingAppChoice(userInput)
        if (pendingAppChoice != null) {
            return ParsedCommand(
                intent = CommandIntent.OPEN_APP,
                rawInput = userInput.trim(),
                targetEntity = pendingAppChoice.packageName,
                messageBody = pendingAppChoice.appName,
                confidence = 0.99f,
                structuredPayload = StructuredCommandPayload(
                    intent = "OPEN_APP",
                    appName = pendingAppChoice.appName
                )
            )
        }

        // 2. Check user-defined custom voice/text shortcuts
        val custom = customCommandService?.matchCommand(userInput)
        if (custom != null) {
            return ParsedCommand(
                intent = CommandIntent.RUN_CUSTOM_COMMAND,
                rawInput = userInput.trim(),
                targetEntity = custom.id,
                messageBody = custom.triggerPhrase,
                confidence = 0.98f
            )
        }

        // 3. Deterministic + JSON IntentParser
        val parsed = intentParser.parse(userInput)
        if (parsed.intent == CommandIntent.MEDIA_PLAY &&
            contextManager?.isYouTubeContextActive() == true &&
            parsed.rawInput.lowercase().contains("my music")
        ) {
            return parsed.copy(targetEntity = "YouTubeMusic")
        }
        return parsed
    }
}
