package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PermDeviceInformation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.android.apps.InstalledAppInfo
import com.example.android.media.AudioStreamTarget
import com.example.android.media.StreamVolumeLevel
import com.example.android.permissions.AndroidPermissionState
import com.example.domain.commands.PendingActionConfirmation
import com.example.managers.QuickSettingTarget
import com.example.managers.SmartphoneControlSnapshot
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartControlScreen(
    snapshot: SmartphoneControlSnapshot,
    phoneControlEnabled: Boolean,
    pendingConfirmation: PendingActionConfirmation? = null,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onToggleFlashlight: (Boolean) -> Unit,
    onAdjustBrightness: (Boolean) -> Unit,
    onSetBrightnessPercent: (Int) -> Unit,
    onSetVolumePercent: (AudioStreamTarget, Int) -> Unit,
    onMuteVolume: (AudioStreamTarget, Boolean) -> Unit,
    onOpenQuickSettings: (QuickSettingTarget) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenPermissionsCenter: () -> Unit,
    onRunCommand: (String) -> Unit,
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var appSearchQuery by remember { mutableStateOf("") }
    val filteredApps = remember(snapshot.installedApps, appSearchQuery) {
        val q = appSearchQuery.trim().lowercase()
        val base = snapshot.installedApps.filter { it.isLaunchable }
        if (q.isEmpty()) base.take(12)
        else base.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }.take(16)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Smart Smartphone Control",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("smart_control_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("smart_control_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh smartphone telemetry"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("smart_control_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (snapshot.lastControlFeedback.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .testTag("smart_control_feedback_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = snapshot.lastControlFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 1. APP CONTROL
            item {
                SmartControlCard(
                    title = "App Control",
                    icon = Icons.Rounded.Apps,
                    badgeText = if (phoneControlEnabled) "ON • ${snapshot.installedApps.size} apps" else "OFF",
                    badgeActive = phoneControlEnabled
                ) {
                    OutlinedTextField(
                        value = appSearchQuery,
                        onValueChange = { appSearchQuery = it },
                        label = { Text("Search installed apps") },
                        placeholder = { Text("YouTube, Chrome, Settings…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("smart_control_app_search")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredApps.forEach { app ->
                            FilterChip(
                                selected = false,
                                onClick = { onLaunchApp(app) },
                                label = { Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("launch_app_chip_${app.packageName}")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenSystemSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("open_android_settings_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Android Settings")
                    }
                }
            }

            // 2. SCREEN AUTOMATION
            item {
                SmartControlCard(
                    title = "Screen Automation",
                    icon = Icons.Rounded.AccessibilityNew,
                    badgeText = if (snapshot.isAccessibilityEnabled) "ON" else "OFF",
                    badgeActive = snapshot.isAccessibilityEnabled
                ) {
                    Text(
                        text = if (snapshot.isAccessibilityEnabled) {
                            "Accessibility is active. User-authorized navigation, scroll, swipe, and screen reading are ready."
                        } else {
                            "Accessibility Service must be manually enabled in Android Settings for tap, scroll, swipe, or screen navigation."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!snapshot.isAccessibilityEnabled) {
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("smart_control_enable_accessibility")
                        ) {
                            Text("Enable Accessibility Service")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Back" to "Go back",
                            "Forward" to "Navigate forward",
                            "Home" to "Go home",
                            "Recents" to "Show recents",
                            "Scroll Up" to "Scroll up",
                            "Scroll Down" to "Scroll down",
                            "Top" to "Go to top",
                            "Bottom" to "Go to bottom",
                            "Swipe Left" to "Swipe left",
                            "Swipe Right" to "Swipe right",
                            "Read Screen" to "Read screen"
                        ).forEach { (label, cmd) ->
                            OutlinedButton(
                                onClick = { onRunCommand(cmd) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // 3. QUICK SETTINGS
            item {
                SmartControlCard(
                    title = "Quick Settings",
                    icon = Icons.Rounded.Tune,
                    badgeText = "Official Panels",
                    badgeActive = true
                ) {
                    Text(
                        text = "Android restricts third-party apps from silently toggling Wi-Fi, Mobile Data, or Airplane Mode. Mikasa uses official System Panels and Accessibility actions transparently.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickSettingActionButton("Quick Settings") {
                            onOpenQuickSettings(QuickSettingTarget.QUICK_SETTINGS_PANEL)
                        }
                        QuickSettingActionButton("Notifications") {
                            onOpenQuickSettings(QuickSettingTarget.NOTIFICATION_SHADE)
                        }
                        QuickSettingActionButton("Internet / Data") {
                            onOpenQuickSettings(QuickSettingTarget.INTERNET_PANEL)
                        }
                        QuickSettingActionButton("Wi-Fi Panel") {
                            onOpenQuickSettings(QuickSettingTarget.WIFI_SETTINGS)
                        }
                        QuickSettingActionButton("Bluetooth") {
                            onOpenQuickSettings(QuickSettingTarget.BLUETOOTH_SETTINGS)
                        }
                        QuickSettingActionButton("Location") {
                            onOpenQuickSettings(QuickSettingTarget.LOCATION_SETTINGS)
                        }
                        QuickSettingActionButton("Volume Panel") {
                            onOpenQuickSettings(QuickSettingTarget.VOLUME_PANEL)
                        }
                    }
                }
            }

            // 4. FLASHLIGHT
            item {
                SmartControlCard(
                    title = "Flashlight",
                    icon = if (snapshot.isFlashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    badgeText = when {
                        !snapshot.hasFlashlightHardware -> "UNAVAILABLE"
                        snapshot.isFlashlightOn -> "ON"
                        else -> "OFF"
                    },
                    badgeActive = snapshot.isFlashlightOn
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (snapshot.hasFlashlightHardware) {
                                    if (snapshot.isFlashlightOn) "Camera torch is ON" else "Camera torch is OFF"
                                } else {
                                    "No camera flash hardware detected"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Live torch state synchronized with Android CameraManager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = snapshot.isFlashlightOn,
                            enabled = snapshot.hasFlashlightHardware,
                            onCheckedChange = onToggleFlashlight,
                            modifier = Modifier.testTag("smart_control_flashlight_switch")
                        )
                    }
                }
            }

            // 5. VOLUME
            item {
                SmartControlCard(
                    title = "Volume",
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    badgeText = "AudioManager",
                    badgeActive = true
                ) {
                    val volumeSnapshot = snapshot.volumeSnapshot
                    if (volumeSnapshot == null) {
                        Text(
                            text = "Audio telemetry unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        VolumeStreamControlRow(
                            stream = volumeSnapshot.media,
                            onSetPercent = { onSetVolumePercent(AudioStreamTarget.MEDIA, it) },
                            onToggleMute = { onMuteVolume(AudioStreamTarget.MEDIA, !volumeSnapshot.media.isMuted) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        VolumeStreamControlRow(
                            stream = volumeSnapshot.ringtone,
                            onSetPercent = { onSetVolumePercent(AudioStreamTarget.RINGTONE, it) },
                            onToggleMute = { onMuteVolume(AudioStreamTarget.RINGTONE, !volumeSnapshot.ringtone.isMuted) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        VolumeStreamControlRow(
                            stream = volumeSnapshot.notification,
                            onSetPercent = { onSetVolumePercent(AudioStreamTarget.NOTIFICATION, it) },
                            onToggleMute = {
                                onMuteVolume(AudioStreamTarget.NOTIFICATION, !volumeSnapshot.notification.isMuted)
                            }
                        )
                    }
                }
            }

            // 6. BRIGHTNESS
            item {
                val b = snapshot.brightnessState
                SmartControlCard(
                    title = "Brightness",
                    icon = Icons.Rounded.BrightnessHigh,
                    badgeText = if (b.canWriteSettings) "ON • ${b.levelPercent}%" else "PERMISSION NEEDED",
                    badgeActive = b.canWriteSettings
                ) {
                    Text(
                        text = "Current brightness: ${b.levelPercent}% (${if (b.isAutomaticMode) "Adaptive" else "Manual"})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (!b.canWriteSettings) {
                        OutlinedButton(
                            onClick = onOpenWriteSettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("grant_write_settings_button")
                        ) {
                            Text("Grant Modify System Settings")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAdjustBrightness(false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Text("Dimmer (-)")
                        }
                        OutlinedButton(
                            onClick = { onAdjustBrightness(true) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Text("Brighter (+)")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(25, 50, 80, 100).forEach { pct ->
                            FilterChip(
                                selected = kotlin.math.abs(b.levelPercent - pct) <= 6,
                                onClick = { onSetBrightnessPercent(pct) },
                                label = { Text("$pct%") }
                            )
                        }
                    }
                }
            }

            // 7. BATTERY INFORMATION
            item {
                val battery = snapshot.batteryDetails
                SmartControlCard(
                    title = "Battery Information",
                    icon = Icons.Rounded.BatteryChargingFull,
                    badgeText = if (battery != null && battery.levelPercent >= 0) {
                        "${battery.levelPercent}% • ${if (battery.isCharging) "CHARGING" else "IDLE"}"
                    } else "UNAVAILABLE",
                    badgeActive = (battery?.levelPercent ?: 0) >= 20
                ) {
                    if (battery == null) {
                        Text("Battery details unavailable.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TelemetryRow("Level", if (battery.levelPercent >= 0) "${battery.levelPercent}%" else "Unknown")
                        TelemetryRow("Charging Status", if (battery.isCharging) "Charging (${battery.chargingSource})" else battery.chargingSource)
                        TelemetryRow(
                            "Temperature",
                            battery.temperatureCelsius?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable"
                        )
                        TelemetryRow("Health", battery.healthLabel)
                    }
                }
            }

            // 8. STORAGE INFORMATION
            item {
                val storage = snapshot.storageDetails
                SmartControlCard(
                    title = "Storage Information",
                    icon = Icons.Rounded.Storage,
                    badgeText = if (storage != null) "${storage.usedPercent}% USED" else "UNAVAILABLE",
                    badgeActive = (storage?.usedPercent ?: 100) < 90
                ) {
                    if (storage == null) {
                        Text("Storage details unavailable.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LinearProgressIndicator(
                            progress = { (storage.usedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                        TelemetryRow("Available Space", storage.availableFormatted)
                        TelemetryRow("Used Space", "${storage.usedFormatted} (${storage.usedPercent}%)")
                        TelemetryRow("Total Internal Storage", storage.totalFormatted)
                    }
                }
            }

            // 9. NETWORK INFORMATION
            item {
                val net = snapshot.networkStatus
                SmartControlCard(
                    title = "Network Information",
                    icon = Icons.Rounded.Wifi,
                    badgeText = if (net?.isConnected == true) "ON • ${net.networkTypeLabel}" else "OFF",
                    badgeActive = net?.isConnected == true
                ) {
                    if (net == null) {
                        Text("Network details unavailable.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TelemetryRow("Wi-Fi", if (net.isWifi) "ON (${net.wifiStatusLabel})" else "OFF")
                        TelemetryRow("Mobile Network", if (net.isCellular) "ON (${net.mobileNetworkStatusLabel})" else "OFF")
                        TelemetryRow("Network Type", net.networkTypeLabel)
                        TelemetryRow("Internet Access", if (net.hasValidatedInternet) "Validated" else if (net.isConnected) "Limited" else "Offline")
                    }
                }
            }

            // 10. DEVICE INFORMATION
            item {
                val dev = snapshot.deviceDetails
                SmartControlCard(
                    title = "Device Information",
                    icon = Icons.Rounded.PermDeviceInformation,
                    badgeText = dev?.let { "Android ${it.androidVersion}" } ?: "INFO",
                    badgeActive = true
                ) {
                    if (dev == null) {
                        Text("Device details unavailable.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TelemetryRow("Manufacturer", dev.manufacturer)
                        TelemetryRow("Model", dev.model)
                        TelemetryRow("Android Version", "${dev.androidVersion} (API ${dev.sdkInt})")
                        TelemetryRow(
                            "RAM (Available / Total)",
                            if (dev.totalRamMb > 0) "${dev.availableRamMb} MB / ${dev.totalRamMb} MB" else "Unavailable"
                        )
                        TelemetryRow("Uptime", dev.uptimeFormatted)
                    }
                }
            }

            // 11. PERMISSION STATUS
            item {
                val grantedCount = snapshot.permissionsSummary.count { it.state == AndroidPermissionState.GRANTED }
                SmartControlCard(
                    title = "Permission Status",
                    icon = Icons.Rounded.Security,
                    badgeText = "$grantedCount / ${snapshot.permissionsSummary.size} ON",
                    badgeActive = grantedCount > 0
                ) {
                    snapshot.permissionsSummary.forEach { perm ->
                        val isOn = perm.state == AndroidPermissionState.GRANTED
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = perm.title,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isOn) "ON • Granted" else "OFF • ${perm.customStatusLabel ?: perm.state.badgeLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOn) StatusEmerald else StatusAmber
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPermissionsCenter,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("smart_control_open_permissions_button")
                    ) {
                        Text("Open Phone Permissions")
                    }
                }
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
                    modifier = Modifier.testTag("smart_control_confirm_button")
                ) {
                    Text(pendingConfirmation.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelAction,
                    modifier = Modifier.testTag("smart_control_cancel_button")
                ) {
                    Text(pendingConfirmation.cancelLabel)
                }
            }
        )
    }
}

@Composable
private fun SmartControlCard(
    title: String,
    icon: ImageVector,
    badgeText: String,
    badgeActive: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val badgeBg: Color
                val badgeFg: Color
                if (badgeActive) {
                    badgeBg = StatusEmerald.copy(alpha = 0.14f)
                    badgeFg = StatusEmerald
                } else {
                    badgeBg = StatusRose.copy(alpha = 0.14f)
                    badgeFg = StatusRose
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun QuickSettingActionButton(
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun VolumeStreamControlRow(
    stream: StreamVolumeLevel,
    onSetPercent: (Int) -> Unit,
    onToggleMute: () -> Unit
) {
    var sliderPercent by remember(stream.percent) { mutableFloatStateOf(stream.percent.toFloat()) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stream.target.label}: ${sliderPercent.roundToInt()}%${if (stream.isMuted) " (Muted)" else ""}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (stream.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (stream.isMuted) "Unmute ${stream.target.label}" else "Mute ${stream.target.label}",
                    tint = if (stream.isMuted) StatusRose else MaterialTheme.colorScheme.primary
                )
            }
        }
        Slider(
            value = sliderPercent,
            onValueChange = { sliderPercent = it },
            onValueChangeFinished = { onSetPercent(sliderPercent.roundToInt()) },
            valueRange = 0f..100f
        )
    }
}

@Composable
private fun TelemetryRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
