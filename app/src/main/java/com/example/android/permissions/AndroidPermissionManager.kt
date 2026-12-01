package com.example.android.permissions

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.android.accessibility.MikasaAccessibilityService
import com.example.android.notifications.MikasaNotificationListenerService

enum class AndroidPermissionState(val badgeLabel: String) {
    GRANTED("Allowed"),
    DENIED("Not Granted"),
    RESTRICTED("Restricted"),
    NOT_AVAILABLE("Not Available"),
    SETUP_REQUIRED("Setup Required")
}

enum class PermissionDomain(val title: String) {
    MICROPHONE("Microphone"),
    CAMERA("Camera"),
    NOTIFICATIONS("Notifications"),
    ACCESSIBILITY("Accessibility"),
    LOCATION("Location"),
    MEDIA("Media"),
    CONTACTS("Contacts"),
    CALENDAR("Calendar"),
    PHONE("Phone"),
    CAMERA_FLASHLIGHT("Flashlight"),
    WRITE_SETTINGS("Modify System Settings")
}

data class DetailedPermissionItem(
    val id: String,
    val domain: PermissionDomain,
    val title: String,
    val purposeDescription: String,
    val capabilities: List<String>,
    val state: AndroidPermissionState,
    val runtimePermissions: List<String> = emptyList(),
    val requiresSystemSettingsSetup: Boolean = false,
    val isSupportedInCurrentApp: Boolean = true,
    val customStatusLabel: String? = null,
    val category: String = "System",
    val settingsActionKey: String? = null,
    val isRequired: Boolean = false
)

class AndroidPermissionManager(
    private val context: Context,
    private val canWriteSettingsProvider: () -> Boolean = {
        runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
    }
) {
    fun checkPermission(permission: String): AndroidPermissionState {
        if (permission == Manifest.permission.POST_NOTIFICATIONS &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            return if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                AndroidPermissionState.GRANTED
            } else {
                AndroidPermissionState.DENIED
            }
        }

        val granted = ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        return if (granted) AndroidPermissionState.GRANTED else AndroidPermissionState.DENIED
    }

    fun getPermissionStatus(domain: PermissionDomain): AndroidPermissionState {
        return when (domain) {
            PermissionDomain.MICROPHONE -> checkPermission(Manifest.permission.RECORD_AUDIO)

            PermissionDomain.CAMERA -> {
                val hasCamera = runCatching {
                    context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
                }.getOrDefault(false)
                if (!hasCamera) {
                    AndroidPermissionState.NOT_AVAILABLE
                } else {
                    checkPermission(Manifest.permission.CAMERA)
                }
            }

            PermissionDomain.NOTIFICATIONS -> {
                if (isNotificationAccessEnabled()) {
                    AndroidPermissionState.GRANTED
                } else {
                    AndroidPermissionState.SETUP_REQUIRED
                }
            }

            PermissionDomain.ACCESSIBILITY -> {
                if (isAccessibilityServiceEnabled()) {
                    AndroidPermissionState.GRANTED
                } else {
                    AndroidPermissionState.SETUP_REQUIRED
                }
            }

            PermissionDomain.LOCATION -> {
                val fine = checkPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                val coarse = checkPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (fine == AndroidPermissionState.GRANTED || coarse == AndroidPermissionState.GRANTED) {
                    AndroidPermissionState.GRANTED
                } else {
                    AndroidPermissionState.DENIED
                }
            }

            PermissionDomain.MEDIA -> {
                // Media key dispatch via AudioManager works without privileged system permission
                AndroidPermissionState.GRANTED
            }

            PermissionDomain.CONTACTS -> checkPermission(Manifest.permission.READ_CONTACTS)

            PermissionDomain.CALENDAR -> checkPermission(Manifest.permission.READ_CALENDAR)

            PermissionDomain.PHONE -> {
                // Direct silent calling/SMS bypassing system dialer is restricted; dialer/compose intent flow is used
                AndroidPermissionState.RESTRICTED
            }

            PermissionDomain.CAMERA_FLASHLIGHT -> {
                val hasFlash = runCatching {
                    context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
                }.getOrDefault(false)
                if (hasFlash) AndroidPermissionState.GRANTED else AndroidPermissionState.NOT_AVAILABLE
            }

            PermissionDomain.WRITE_SETTINGS -> {
                val canWrite = runCatching { canWriteSettingsProvider() }.getOrDefault(false)
                if (canWrite) AndroidPermissionState.GRANTED else AndroidPermissionState.SETUP_REQUIRED
            }
        }
    }

    /**
     * Triggers the appropriate Android runtime permission callback or opens system settings
     * for special access (Accessibility / Notification Listener). Never bypasses system flows.
     */
    fun requestPermission(
        domain: PermissionDomain,
        launchRuntimePermissions: (Array<String>) -> Unit
    ) {
        when (domain) {
            PermissionDomain.MICROPHONE ->
                launchRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            PermissionDomain.CAMERA ->
                launchRuntimePermissions(arrayOf(Manifest.permission.CAMERA))
            PermissionDomain.LOCATION ->
                launchRuntimePermissions(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                )
            PermissionDomain.CONTACTS ->
                launchRuntimePermissions(arrayOf(Manifest.permission.READ_CONTACTS))
            PermissionDomain.CALENDAR ->
                launchRuntimePermissions(arrayOf(Manifest.permission.READ_CALENDAR))
            PermissionDomain.NOTIFICATIONS,
            PermissionDomain.ACCESSIBILITY,
            PermissionDomain.PHONE,
            PermissionDomain.WRITE_SETTINGS -> openPermissionSettings(domain)
            PermissionDomain.MEDIA,
            PermissionDomain.CAMERA_FLASHLIGHT -> Unit
        }
    }

    fun openPermissionSettings(domain: PermissionDomain): Boolean {
        val intent = when (domain) {
            PermissionDomain.ACCESSIBILITY ->
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            PermissionDomain.NOTIFICATIONS ->
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            PermissionDomain.WRITE_SETTINGS ->
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            else ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return launchIntentWithFallback(intent)
    }

    fun openPermissionSettingsForItem(item: DetailedPermissionItem): Boolean {
        val intent = when (item.settingsActionKey) {
            "POST_NOTIFICATIONS" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            }
            "NOTIFICATION_LISTENER" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "ACCESSIBILITY" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "BATTERY_OPTIMIZATION" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            "WRITE_SETTINGS" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            else -> return openPermissionSettings(item.domain)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentWithFallback(intent)
    }

    private fun launchIntentWithFallback(intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    fun collectMissingRuntimePermissions(): List<String> {
        val declared = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALENDAR
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            declared.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return declared.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        if (MikasaAccessibilityService.isConnected.value) return true
        val expectedComponent = ComponentName(context, MikasaAccessibilityService::class.java)
        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()

        return enabledServices
            .split(':')
            .any { entry ->
                ComponentName.unflattenFromString(entry) == expectedComponent ||
                    entry.equals(expectedComponent.flattenToString(), ignoreCase = true) ||
                    entry.equals(expectedComponent.flattenToShortString(), ignoreCase = true)
            }
    }

    fun isNotificationAccessEnabled(): Boolean {
        if (MikasaNotificationListenerService.isConnected.value) return true
        return runCatching {
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }.getOrDefault(false)
    }

    fun getAllPermissionsOverview(): List<DetailedPermissionItem> {
        val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkPermission(Manifest.permission.POST_NOTIFICATIONS) == AndroidPermissionState.GRANTED
        } else {
            true
        }

        val notifStatus = when {
            isNotificationAccessEnabled() && postNotifGranted -> AndroidPermissionState.GRANTED
            !isNotificationAccessEnabled() -> AndroidPermissionState.SETUP_REQUIRED
            else -> AndroidPermissionState.DENIED
        }

        return listOf(
            DetailedPermissionItem(
                id = "perm_microphone",
                domain = PermissionDomain.MICROPHONE,
                title = "Microphone",
                purposeDescription = "Speech recognition & voice commands only when you tap Mic or enable active Voice Mode.",
                capabilities = listOf("Speech recognition", "Voice commands", "Hey Mikasa wake service"),
                state = getPermissionStatus(PermissionDomain.MICROPHONE),
                runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO),
                isRequired = true
            ),
            DetailedPermissionItem(
                id = "perm_camera",
                domain = PermissionDomain.CAMERA,
                title = "Camera (Live Vision)",
                purposeDescription = "Used only when you open Camera Vision to show objects, notes, or text to Mikasa.",
                capabilities = listOf("Camera Vision", "Capture & Ask"),
                state = getPermissionStatus(PermissionDomain.CAMERA),
                runtimePermissions = listOf(Manifest.permission.CAMERA),
                isRequired = false
            ),
            DetailedPermissionItem(
                id = "perm_notifications",
                domain = PermissionDomain.NOTIFICATIONS,
                title = "Notification Access",
                purposeDescription = "Allows reading active notifications only when you ask Mikasa. Private notifications are never stored permanently.",
                capabilities = listOf("Notification access", "User-authorized notification reading"),
                state = notifStatus,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else emptyList(),
                requiresSystemSettingsSetup = true
            ),
            DetailedPermissionItem(
                id = "perm_accessibility",
                domain = PermissionDomain.ACCESSIBILITY,
                title = "Accessibility Service",
                purposeDescription = "Performs user-requested screen actions (Back, Home, Scroll, Tap, Type) and reads visible non-password labels. Never runs hidden surveillance.",
                capabilities = listOf("Screen interaction", "Supported app control"),
                state = getPermissionStatus(PermissionDomain.ACCESSIBILITY),
                requiresSystemSettingsSetup = true
            ),
            DetailedPermissionItem(
                id = "perm_location",
                domain = PermissionDomain.LOCATION,
                title = "Location",
                purposeDescription = "Retrieves your current city/coordinates only when you ask (e.g., \"Meri location batao\"). Never stored permanently.",
                capabilities = listOf("Current location", "Location-based routines"),
                state = getPermissionStatus(PermissionDomain.LOCATION),
                runtimePermissions = listOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            ),
            DetailedPermissionItem(
                id = "perm_media",
                domain = PermissionDomain.MEDIA,
                title = "Media Control",
                purposeDescription = "Sends standard Play, Pause, Next, Previous, and Volume controls to your active media player.",
                capabilities = listOf("Music/media control"),
                state = getPermissionStatus(PermissionDomain.MEDIA)
            ),
            DetailedPermissionItem(
                id = "perm_contacts",
                domain = PermissionDomain.CONTACTS,
                title = "Contacts",
                purposeDescription = "Optional access used only when resolving a contact name for confirmed message compose flows.",
                capabilities = listOf("Contact-based commands when required"),
                state = getPermissionStatus(PermissionDomain.CONTACTS),
                runtimePermissions = listOf(Manifest.permission.READ_CONTACTS)
            ),
            DetailedPermissionItem(
                id = "perm_calendar",
                domain = PermissionDomain.CALENDAR,
                title = "Calendar",
                purposeDescription = "Optional access for reading upcoming events and routine scheduling when enabled by you.",
                capabilities = listOf("Calendar/routine integration when required"),
                state = getPermissionStatus(PermissionDomain.CALENDAR),
                runtimePermissions = listOf(Manifest.permission.READ_CALENDAR)
            ),
            DetailedPermissionItem(
                id = "perm_phone",
                domain = PermissionDomain.PHONE,
                title = "Phone & Messaging",
                purposeDescription = "Mikasa opens official Dialer and Messaging compose screens with your confirmation rather than silent calling.",
                capabilities = listOf("Dialer handoff", "Confirmed message compose"),
                state = getPermissionStatus(PermissionDomain.PHONE),
                requiresSystemSettingsSetup = false
            ),
            DetailedPermissionItem(
                id = "perm_flashlight",
                domain = PermissionDomain.CAMERA_FLASHLIGHT,
                title = "Flashlight / Torch",
                purposeDescription = "Controls device torch using CameraManager when flash hardware is present.",
                capabilities = listOf("Flashlight on/off"),
                state = getPermissionStatus(PermissionDomain.CAMERA_FLASHLIGHT),
                requiresSystemSettingsSetup = false
            ),
            DetailedPermissionItem(
                id = "perm_write_settings",
                domain = PermissionDomain.WRITE_SETTINGS,
                title = "System Brightness Control",
                purposeDescription = "Required only if you ask Mikasa to increase or decrease screen brightness.",
                capabilities = listOf("Brightness up/down"),
                state = getPermissionStatus(PermissionDomain.WRITE_SETTINGS),
                requiresSystemSettingsSetup = true
            )
        )
    }

    fun getPhonePermissionsDashboard(): List<DetailedPermissionItem> {
        val micState = getPermissionStatus(PermissionDomain.MICROPHONE)
        val postNotifState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                AndroidPermissionState.GRANTED
            } else {
                AndroidPermissionState.DENIED
            }
        }
        val notifListenerState = if (isNotificationAccessEnabled()) {
            AndroidPermissionState.GRANTED
        } else {
            AndroidPermissionState.DENIED
        }
        val locationState = getPermissionStatus(PermissionDomain.LOCATION)
        val contactsState = getPermissionStatus(PermissionDomain.CONTACTS)
        val calendarState = getPermissionStatus(PermissionDomain.CALENDAR)
        val accessibilityState = if (isAccessibilityServiceEnabled()) {
            AndroidPermissionState.GRANTED
        } else {
            AndroidPermissionState.DENIED
        }
        val fgServiceState = if (micState == AndroidPermissionState.GRANTED) {
            AndroidPermissionState.GRANTED
        } else {
            AndroidPermissionState.DENIED
        }
        val batteryExemptState = if (isBatteryOptimizationIgnored()) {
            AndroidPermissionState.GRANTED
        } else {
            AndroidPermissionState.DENIED
        }
        val writeSettingsState = if (runCatching { canWriteSettingsProvider() }.getOrDefault(false)) {
            AndroidPermissionState.GRANTED
        } else {
            AndroidPermissionState.DENIED
        }
        val hasCamera = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }.getOrDefault(false)
        val cameraState = getPermissionStatus(PermissionDomain.CAMERA)
        val hasFlash = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        }.getOrDefault(false)

        return listOf(
            DetailedPermissionItem(
                id = "dash_microphone",
                domain = PermissionDomain.MICROPHONE,
                title = "Microphone",
                purposeDescription = "Speech recognition, voice commands & \"Hey Mikasa\" wake standby.",
                capabilities = listOf("Voice input", "Hey Mikasa standby"),
                state = micState,
                runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO),
                customStatusLabel = if (micState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Runtime",
                settingsActionKey = "APP_DETAILS",
                isRequired = true
            ),
            DetailedPermissionItem(
                id = "dash_camera",
                domain = PermissionDomain.CAMERA,
                title = "Camera (Live Vision)",
                purposeDescription = if (hasCamera) {
                    "Optional live camera preview & scene/text analysis when you open Camera Vision."
                } else {
                    "No camera hardware detected on this device."
                },
                capabilities = listOf("Live Camera Vision", "Capture & Ask"),
                state = cameraState,
                runtimePermissions = if (hasCamera) listOf(Manifest.permission.CAMERA) else emptyList(),
                isSupportedInCurrentApp = hasCamera,
                customStatusLabel = when (cameraState) {
                    AndroidPermissionState.GRANTED -> "Granted"
                    AndroidPermissionState.NOT_AVAILABLE -> "Not Available"
                    else -> "Not Granted"
                },
                category = "Runtime",
                settingsActionKey = "APP_DETAILS",
                isRequired = false
            ),
            DetailedPermissionItem(
                id = "dash_notifications",
                domain = PermissionDomain.NOTIFICATIONS,
                title = "Notifications",
                purposeDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "Shows foreground wake service notice & user reminders (Android 13+ POST_NOTIFICATIONS)."
                } else {
                    "Shows foreground wake service notice & user reminders."
                },
                capabilities = listOf("Wake indicator", "Reminders"),
                state = postNotifState,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else emptyList(),
                requiresSystemSettingsSetup = true,
                customStatusLabel = if (postNotifState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Runtime",
                settingsActionKey = "POST_NOTIFICATIONS"
            ),
            DetailedPermissionItem(
                id = "dash_notification_listener",
                domain = PermissionDomain.NOTIFICATIONS,
                title = "Notification Listener",
                purposeDescription = "Reads active notifications only when you explicitly ask Mikasa.",
                capabilities = listOf("Read notifications on request"),
                state = notifListenerState,
                requiresSystemSettingsSetup = true,
                customStatusLabel = if (notifListenerState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Special Access",
                settingsActionKey = "NOTIFICATION_LISTENER"
            ),
            DetailedPermissionItem(
                id = "dash_accessibility",
                domain = PermissionDomain.ACCESSIBILITY,
                title = "Accessibility Service",
                purposeDescription = "Tap, Long Press, Swipe, Scroll, Back, Home, Recents, Focus, Type & Select when asked.",
                capabilities = listOf("Tap & Long Press", "Scroll & Swipe", "Back / Home / Recents", "Focus & Type"),
                state = accessibilityState,
                requiresSystemSettingsSetup = true,
                customStatusLabel = if (accessibilityState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Special Access",
                settingsActionKey = "ACCESSIBILITY"
            ),
            DetailedPermissionItem(
                id = "dash_foreground_service",
                domain = PermissionDomain.MICROPHONE,
                title = "Foreground Service (Microphone)",
                purposeDescription = "Keeps \"Hey Mikasa\" microphone listener reliable while app is active.",
                capabilities = listOf("Foreground wake standby"),
                state = fgServiceState,
                runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO),
                customStatusLabel = if (fgServiceState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Background",
                settingsActionKey = "APP_DETAILS"
            ),
            DetailedPermissionItem(
                id = "dash_battery_opt",
                domain = PermissionDomain.MICROPHONE,
                title = "Battery Optimization Exemption",
                purposeDescription = "Prevents Android OEMs from killing the \"Hey Mikasa\" foreground service.",
                capabilities = listOf("Unrestricted wake reliability"),
                state = batteryExemptState,
                requiresSystemSettingsSetup = true,
                customStatusLabel = if (batteryExemptState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Background",
                settingsActionKey = "BATTERY_OPTIMIZATION"
            ),
            DetailedPermissionItem(
                id = "dash_write_settings",
                domain = PermissionDomain.WRITE_SETTINGS,
                title = "Modify System Settings (Brightness)",
                purposeDescription = "Allows \"Increase brightness\" & \"Decrease brightness\" voice controls.",
                capabilities = listOf("Screen brightness adjustment"),
                state = writeSettingsState,
                requiresSystemSettingsSetup = true,
                customStatusLabel = if (writeSettingsState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Device Control",
                settingsActionKey = "WRITE_SETTINGS"
            ),
            DetailedPermissionItem(
                id = "dash_location",
                domain = PermissionDomain.LOCATION,
                title = "Location",
                purposeDescription = "Fetches current location only when you ask (\"Meri location batao\").",
                capabilities = listOf("Current GPS / city lookup"),
                state = locationState,
                runtimePermissions = listOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ),
                customStatusLabel = if (locationState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Runtime",
                settingsActionKey = "APP_DETAILS"
            ),
            DetailedPermissionItem(
                id = "dash_contacts",
                domain = PermissionDomain.CONTACTS,
                title = "Contacts",
                purposeDescription = "Resolves contact names when you confirm a call or message.",
                capabilities = listOf("Contact name lookup"),
                state = contactsState,
                runtimePermissions = listOf(Manifest.permission.READ_CONTACTS),
                customStatusLabel = if (contactsState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Runtime",
                settingsActionKey = "APP_DETAILS"
            ),
            DetailedPermissionItem(
                id = "dash_calendar",
                domain = PermissionDomain.CALENDAR,
                title = "Calendar",
                purposeDescription = "Reads upcoming events for routines & schedule summaries.",
                capabilities = listOf("Daily schedule awareness"),
                state = calendarState,
                runtimePermissions = listOf(Manifest.permission.READ_CALENDAR),
                customStatusLabel = if (calendarState == AndroidPermissionState.GRANTED) "Granted" else "Not Granted",
                category = "Runtime",
                settingsActionKey = "APP_DETAILS"
            ),
            DetailedPermissionItem(
                id = "dash_storage_media",
                domain = PermissionDomain.MEDIA,
                title = "Storage / Media",
                purposeDescription = "Uses Android Photo Picker (zero storage permission needed) & AudioManager media keys.",
                capabilities = listOf("Photo Picker", "Media Play / Pause / Next / Volume"),
                state = AndroidPermissionState.GRANTED,
                customStatusLabel = "Granted",
                category = "Scoped"
            ),
            DetailedPermissionItem(
                id = "dash_camera_torch",
                domain = PermissionDomain.CAMERA_FLASHLIGHT,
                title = "Flashlight / Torch",
                purposeDescription = if (hasFlash) {
                    "Flashlight uses CameraManager torch without needing full Camera preview permission."
                } else {
                    "No camera flash hardware detected on this device."
                },
                capabilities = listOf(if (hasFlash) "Torch via CameraManager" else "Hardware unavailable"),
                state = if (hasFlash) AndroidPermissionState.GRANTED else AndroidPermissionState.NOT_AVAILABLE,
                isSupportedInCurrentApp = hasFlash,
                customStatusLabel = if (hasFlash) "Granted" else "Not applicable on this device",
                category = "Hardware",
                isRequired = false
            ),
            DetailedPermissionItem(
                id = "dash_bluetooth",
                domain = PermissionDomain.PHONE,
                title = "Bluetooth / Nearby Devices",
                purposeDescription = "Not used in this build (audio routing follows Android system media/BT automatically).",
                capabilities = listOf("Automatic system audio routing"),
                state = AndroidPermissionState.NOT_AVAILABLE,
                isSupportedInCurrentApp = false,
                customStatusLabel = "Not applicable on this device",
                category = "System"
            ),
            DetailedPermissionItem(
                id = "dash_phone_dialer",
                domain = PermissionDomain.PHONE,
                title = "Phone / Dialer",
                purposeDescription = "Uses official Android Dialer (ACTION_DIAL) with confirmation; silent CALL_PHONE is never requested.",
                capabilities = listOf("Confirmed dialer handoff"),
                state = AndroidPermissionState.NOT_AVAILABLE,
                isSupportedInCurrentApp = true,
                customStatusLabel = "Not applicable on this device",
                category = "System"
            ),
            DetailedPermissionItem(
                id = "dash_overlay",
                domain = PermissionDomain.PHONE,
                title = "Display Over Other Apps (Overlay)",
                purposeDescription = "Not required; Mikasa uses official foreground notification & Accessibility gestures.",
                capabilities = listOf("Foreground service UI"),
                state = AndroidPermissionState.NOT_AVAILABLE,
                isSupportedInCurrentApp = false,
                customStatusLabel = "Not applicable on this device",
                category = "System"
            )
        )
    }
}
