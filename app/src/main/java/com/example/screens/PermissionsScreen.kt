package com.example.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.android.permissions.AndroidPermissionState
import com.example.android.permissions.DetailedPermissionItem
import com.example.android.permissions.PermissionDomain
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PermissionsScreen(
    permissions: List<DetailedPermissionItem>,
    onBack: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenPermissionSettings: (PermissionDomain) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPermissionItemSettings: (DetailedPermissionItem) -> Unit = { onOpenPermissionSettings(it.domain) }
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val missingRuntimePermissions = remember(permissions) {
        permissions
            .filter { it.state != AndroidPermissionState.GRANTED && it.runtimePermissions.isNotEmpty() }
            .flatMap { it.runtimePermissions }
            .distinct()
    }
    val nextMissingSpecialItem = remember(permissions) {
        permissions.firstOrNull {
            it.requiresSystemSettingsSetup &&
                it.runtimePermissions.isEmpty() &&
                it.state != AndroidPermissionState.GRANTED &&
                it.state != AndroidPermissionState.NOT_AVAILABLE
        }
    }
    val grantedCount = remember(permissions) {
        permissions.count { it.state == AndroidPermissionState.GRANTED }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(id = R.string.permissions_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("permissions_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefreshPermissions,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("permissions_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh permission statuses"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Phone Permissions ($grantedCount/${permissions.size} Granted)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Har permission sirf aapki explicit approval par official Android dialogs ya system Settings se enable hoti hai. Mikasa kabhi fake status ya silent bypass nahi karti.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (missingRuntimePermissions.isNotEmpty()) {
                                    runtimePermissionLauncher.launch(missingRuntimePermissions.toTypedArray())
                                } else if (nextMissingSpecialItem != null) {
                                    onOpenPermissionItemSettings(nextMissingSpecialItem)
                                } else {
                                    onRefreshPermissions()
                                }
                            },
                            enabled = missingRuntimePermissions.isNotEmpty() || nextMissingSpecialItem != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("grant_all_permissions_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                when {
                                    missingRuntimePermissions.isNotEmpty() ->
                                        "Grant All Available Permissions (${missingRuntimePermissions.size})"
                                    nextMissingSpecialItem != null ->
                                        "Setup Next: ${nextMissingSpecialItem.title}"
                                    else ->
                                        "All Available Permissions Granted"
                                }
                            )
                        }
                    }
                }
            }

            items(permissions, key = { it.id }) { item ->
                PermissionDomainCard(
                    item = item,
                    onRequestRuntime = { perms ->
                        runtimePermissionLauncher.launch(perms.toTypedArray())
                    },
                    onOpenSettings = { onOpenPermissionItemSettings(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionDomainCard(
    item: DetailedPermissionItem,
    onRequestRuntime: (List<String>) -> Unit,
    onOpenSettings: () -> Unit
) {
    val badgeLabel = item.customStatusLabel ?: when (item.state) {
        AndroidPermissionState.GRANTED -> "Granted"
        AndroidPermissionState.DENIED, AndroidPermissionState.SETUP_REQUIRED -> "Not Granted"
        AndroidPermissionState.NOT_AVAILABLE, AndroidPermissionState.RESTRICTED -> "Not applicable on this device"
    }

    val (statusIcon, statusTint, statusBg) = when (item.state) {
        AndroidPermissionState.GRANTED ->
            Triple(Icons.Rounded.CheckCircle, StatusEmerald, StatusEmerald.copy(alpha = 0.16f))
        AndroidPermissionState.SETUP_REQUIRED, AndroidPermissionState.DENIED ->
            Triple(Icons.Rounded.WarningAmber, StatusRose, StatusRose.copy(alpha = 0.16f))
        AndroidPermissionState.RESTRICTED ->
            Triple(Icons.Rounded.Block, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
        AndroidPermissionState.NOT_AVAILABLE ->
            Triple(Icons.Rounded.Block, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .testTag("permission_card_${item.domain.name.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = iconForDomain(item.domain),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val metaLabel = buildString {
                            if (item.category.isNotBlank()) append(item.category)
                            if (item.category.isNotBlank()) append(" • ")
                            append(if (item.isRequired) "Required" else "Optional")
                        }
                        Text(
                            text = metaLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isRequired) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                PermissionStatusBadge(
                    label = badgeLabel,
                    icon = statusIcon,
                    tint = statusTint,
                    background = statusBg
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.purposeDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (item.capabilities.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.capabilities.forEach { capability ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = capability,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            val showRuntimeButton = item.runtimePermissions.isNotEmpty() &&
                item.state != AndroidPermissionState.GRANTED &&
                item.state != AndroidPermissionState.NOT_AVAILABLE
            val showSettingsButton = item.state != AndroidPermissionState.NOT_AVAILABLE &&
                item.domain != PermissionDomain.MEDIA &&
                (item.requiresSystemSettingsSetup || item.state == AndroidPermissionState.DENIED)

            if (showRuntimeButton || showSettingsButton) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        item.domain == PermissionDomain.ACCESSIBILITY -> {
                            if (item.state != AndroidPermissionState.GRANTED) {
                                Button(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("setup_accessibility_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Settings")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("manage_accessibility_button")
                                ) {
                                    Text("Open Settings")
                                }
                            }
                        }

                        showRuntimeButton -> {
                            Button(
                                onClick = { onRequestRuntime(item.runtimePermissions) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("allow_${item.domain.name.lowercase()}_button")
                            ) {
                                Text("Grant")
                            }
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_${item.domain.name.lowercase()}_button")
                            ) {
                                Text("Open Settings")
                            }
                        }

                        showSettingsButton -> {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_settings_${item.domain.name.lowercase()}_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Settings")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusBadge(
    label: String,
    icon: ImageVector,
    tint: Color,
    background: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = background
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = tint
            )
        }
    }
}

private fun iconForDomain(domain: PermissionDomain): ImageVector = when (domain) {
    PermissionDomain.MICROPHONE -> Icons.Rounded.Mic
    PermissionDomain.CAMERA -> Icons.Rounded.CameraAlt
    PermissionDomain.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    PermissionDomain.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
    PermissionDomain.LOCATION -> Icons.Rounded.LocationOn
    PermissionDomain.MEDIA -> Icons.Rounded.MusicNote
    PermissionDomain.CONTACTS -> Icons.Rounded.Contacts
    PermissionDomain.CALENDAR -> Icons.Rounded.CalendarMonth
    PermissionDomain.PHONE -> Icons.Rounded.PhoneAndroid
    PermissionDomain.CAMERA_FLASHLIGHT -> Icons.Rounded.FlashlightOn
    PermissionDomain.WRITE_SETTINGS -> Icons.Rounded.BrightnessHigh
}
