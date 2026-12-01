package com.example.types

enum class PermissionPhase(val badgeText: String) {
    PHASE_1_ACTIVE("Phase 1 • Active"),
    PHASE_2_PLANNED("Phase 2 • Planned"),
    PHASE_3_PLANNED("Phase 3 • Planned")
}

enum class PermissionCategory {
    VOICE_AUDIO,
    CONNECTIVITY,
    DEVICE_AUTOMATION,
    PERSONAL_CONTEXT
}

data class AppPermissionItem(
    val id: String,
    val title: String,
    val androidPermission: String?,
    val description: String,
    val phase: PermissionPhase,
    val category: PermissionCategory,
    val isGranted: Boolean = false,
    val isRuntimeRequestable: Boolean = false
)
