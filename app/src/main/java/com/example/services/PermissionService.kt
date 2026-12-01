package com.example.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.types.AppPermissionItem
import com.example.types.PermissionCategory
import com.example.types.PermissionPhase

class PermissionService(
    private val context: Context
) {
    fun getPermissionsOverview(): List<AppPermissionItem> {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val internetGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.INTERNET
        ) == PackageManager.PERMISSION_GRANTED

        return listOf(
            AppPermissionItem(
                id = "mic_audio",
                title = "Microphone (Voice Input)",
                androidPermission = Manifest.permission.RECORD_AUDIO,
                description = "Allows talking to Mikasa using voice input in Hindi, English, or Hinglish.",
                phase = PermissionPhase.PHASE_1_ACTIVE,
                category = PermissionCategory.VOICE_AUDIO,
                isGranted = micGranted,
                isRuntimeRequestable = true
            ),
            AppPermissionItem(
                id = "internet_access",
                title = "Network & Gemini API",
                androidPermission = Manifest.permission.INTERNET,
                description = "Required to connect securely to Google Gemini AI services.",
                phase = PermissionPhase.PHASE_1_ACTIVE,
                category = PermissionCategory.CONNECTIVITY,
                isGranted = internetGranted,
                isRuntimeRequestable = false
            ),
            AppPermissionItem(
                id = "location_phase2",
                title = "Location Access",
                androidPermission = null,
                description = "Used in Phase 2 for weather, local commute updates, and location-aware reminders.",
                phase = PermissionPhase.PHASE_2_PLANNED,
                category = PermissionCategory.PERSONAL_CONTEXT,
                isGranted = false,
                isRuntimeRequestable = false
            ),
            AppPermissionItem(
                id = "notifications_phase2",
                title = "Reminders & Notifications",
                androidPermission = null,
                description = "Used in Phase 2 to schedule smart alarms, study timers, and daily routines.",
                phase = PermissionPhase.PHASE_2_PLANNED,
                category = PermissionCategory.DEVICE_AUTOMATION,
                isGranted = false,
                isRuntimeRequestable = false
            ),
            AppPermissionItem(
                id = "contacts_messaging_phase3",
                title = "Contacts & Messaging",
                androidPermission = null,
                description = "Used in Phase 3 for WhatsApp/SMS drafting with explicit per-action confirmation.",
                phase = PermissionPhase.PHASE_3_PLANNED,
                category = PermissionCategory.PERSONAL_CONTEXT,
                isGranted = false,
                isRuntimeRequestable = false
            ),
            AppPermissionItem(
                id = "accessibility_phase3",
                title = "Assistant & Device Control",
                androidPermission = null,
                description = "Used in Phase 3 for hands-free app launching, media controls, and screen actions.",
                phase = PermissionPhase.PHASE_3_PLANNED,
                category = PermissionCategory.DEVICE_AUTOMATION,
                isGranted = false,
                isRuntimeRequestable = false
            )
        )
    }
}
