package com.example.services

import android.content.Context
import com.example.types.ReminderItem
import com.example.types.RoutineActionType
import com.example.types.RoutineItem
import com.example.types.RoutineTriggerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

sealed interface RoutineRunOutcome {
    data class OpenStudyMode(val topic: String, val message: String) : RoutineRunOutcome
    data class OpenCodingMode(val prompt: String, val message: String) : RoutineRunOutcome
    data class SpeakOrNotify(val message: String, val speakText: String? = null) : RoutineRunOutcome
    data class AndroidAppVersionOnly(val message: String) : RoutineRunOutcome
}

class RoutineScheduler {
    fun describeSchedule(routine: RoutineItem): String {
        val status = if (routine.isEnabled) "Active" else "Paused"
        return "${routine.triggerType.label} • ${routine.timeLabel} (${routine.repeatDays}) • $status"
    }
}

class RoutineManager(
    context: Context
) {
    private val storageFile = File(context.filesDir, "mikasa_routines.json")

    fun loadAll(): List<RoutineItem> {
        return try {
            if (!storageFile.exists()) return emptyList()
            val array = JSONArray(storageFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val trigger = runCatching {
                        RoutineTriggerType.valueOf(obj.optString("triggerType", RoutineTriggerType.DAILY.name))
                    }.getOrDefault(RoutineTriggerType.DAILY)
                    val action = runCatching {
                        RoutineActionType.valueOf(obj.optString("actionType", RoutineActionType.START_STUDY_MODE.name))
                    }.getOrDefault(RoutineActionType.START_STUDY_MODE)

                    add(
                        RoutineItem(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            triggerType = trigger,
                            timeLabel = obj.optString("timeLabel", "07:00 PM"),
                            repeatDays = obj.optString("repeatDays", "Daily"),
                            actionType = action,
                            actionPayload = obj.optString("actionPayload", ""),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveAll(items: List<RoutineItem>) {
        withContext(Dispatchers.IO) {
            try {
                storageFile.parentFile?.mkdirs()
                val array = JSONArray()
                items.forEach { item ->
                    array.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("name", item.name)
                            put("triggerType", item.triggerType.name)
                            put("timeLabel", item.timeLabel)
                            put("repeatDays", item.repeatDays)
                            put("actionType", item.actionType.name)
                            put("actionPayload", item.actionPayload)
                            put("isEnabled", item.isEnabled)
                            put("createdAtMillis", item.createdAtMillis)
                        }
                    )
                }
                storageFile.writeText(array.toString())
            } catch (_: Exception) {
                // Resilient persistence
            }
        }
    }
}

class RoutineService(
    context: Context,
    private val manager: RoutineManager = RoutineManager(context),
    private val scheduler: RoutineScheduler = RoutineScheduler()
) {
    private val _routines = MutableStateFlow<List<RoutineItem>>(emptyList())
    val routines: StateFlow<List<RoutineItem>> = _routines.asStateFlow()

    init {
        _routines.value = manager.loadAll()
    }

    suspend fun createRoutine(
        name: String,
        triggerType: RoutineTriggerType = RoutineTriggerType.DAILY,
        timeLabel: String = "07:00 PM",
        repeatDays: String = "Daily",
        actionType: RoutineActionType = RoutineActionType.START_STUDY_MODE,
        actionPayload: String = ""
    ): RoutineItem {
        val routine = RoutineItem(
            name = name.trim().ifBlank { "My Routine" },
            triggerType = triggerType,
            timeLabel = timeLabel.trim().ifBlank { "07:00 PM" },
            repeatDays = repeatDays.trim().ifBlank { "Daily" },
            actionType = actionType,
            actionPayload = actionPayload.trim(),
            isEnabled = true
        )
        val updated = listOf(routine) + _routines.value
        _routines.value = updated
        manager.saveAll(updated)
        return routine
    }

    suspend fun updateRoutine(
        id: String,
        name: String,
        triggerType: RoutineTriggerType,
        timeLabel: String,
        repeatDays: String,
        actionType: RoutineActionType,
        actionPayload: String
    ) {
        val updated = _routines.value.map { item ->
            if (item.id == id) {
                item.copy(
                    name = name.trim().ifBlank { item.name },
                    triggerType = triggerType,
                    timeLabel = timeLabel.trim().ifBlank { item.timeLabel },
                    repeatDays = repeatDays.trim().ifBlank { item.repeatDays },
                    actionType = actionType,
                    actionPayload = actionPayload.trim()
                )
            } else item
        }
        _routines.value = updated
        manager.saveAll(updated)
    }

    suspend fun toggleRoutine(id: String) {
        val updated = _routines.value.map {
            if (it.id == id) it.copy(isEnabled = !it.isEnabled) else it
        }
        _routines.value = updated
        manager.saveAll(updated)
    }

    suspend fun deleteRoutine(id: String) {
        val updated = _routines.value.filterNot { it.id == id }
        _routines.value = updated
        manager.saveAll(updated)
    }

    fun executeRoutine(routine: RoutineItem): RoutineRunOutcome {
        return when (routine.actionType) {
            RoutineActionType.START_STUDY_MODE ->
                RoutineRunOutcome.OpenStudyMode(
                    topic = routine.actionPayload.ifBlank { routine.name },
                    message = "Routine '${routine.name}' started — opening Study Mode."
                )

            RoutineActionType.OPEN_CODING_MODE ->
                RoutineRunOutcome.OpenCodingMode(
                    prompt = routine.actionPayload,
                    message = "Routine '${routine.name}' started — opening Coding Mode."
                )

            RoutineActionType.SHOW_REMINDER ->
                RoutineRunOutcome.SpeakOrNotify(
                    message = "Routine Reminder (${routine.name}): ${routine.actionPayload.ifBlank { routine.timeLabel }}"
                )

            RoutineActionType.SPEAK_MESSAGE -> {
                val msg = routine.actionPayload.ifBlank { "Time for your ${routine.name} routine!" }
                RoutineRunOutcome.SpeakOrNotify(message = msg, speakText = msg)
            }

            RoutineActionType.CREATE_TASK ->
                RoutineRunOutcome.SpeakOrNotify(
                    message = "Checklist for '${routine.name}': ${routine.actionPayload.ifBlank { "Ready to begin!" }}"
                )

            RoutineActionType.OPEN_APP, RoutineActionType.PLAY_MEDIA ->
                RoutineRunOutcome.AndroidAppVersionOnly(
                    message = "Ye action Android app version me background permission/foreground tap ke through available hoga."
                )
        }
    }

    fun describeRoutine(routine: RoutineItem): String = scheduler.describeSchedule(routine)

    fun buildPlanSummary(
        forTomorrow: Boolean,
        reminders: List<ReminderItem>
    ): String {
        val activeRoutines = _routines.value.filter { it.isEnabled }
        val pendingReminders = reminders.filter { !it.isCompleted }
        val heading = if (forTomorrow) "Kal ka Plan (Tomorrow)" else "Aaj ka Plan (Today)"

        return buildString {
            appendLine("**$heading**")
            if (activeRoutines.isEmpty()) {
                appendLine("• Active Routines: Abhi koi routine active nahi hai.")
            } else {
                appendLine("• Active Routines (${activeRoutines.size}):")
                activeRoutines.take(5).forEach { r ->
                    appendLine("  - ${r.name} • ${r.timeLabel} (${r.actionType.label})")
                }
            }
            appendLine()
            if (pendingReminders.isEmpty()) {
                appendLine("• Reminders: Koi pending reminder nahi hai.")
            } else {
                appendLine("• Pending Reminders (${pendingReminders.size}):")
                pendingReminders.take(5).forEach { rem ->
                    appendLine("  - ${rem.title} (${rem.scheduledTimeLabel})")
                }
            }
        }.trim()
    }
}
