package com.example.services

import android.content.Context
import com.example.types.CustomCommandActionType
import com.example.types.CustomCommandItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CustomCommandService(
    context: Context
) {
    private val storageFile = File(context.filesDir, "mikasa_custom_commands.json")
    private val _commands = MutableStateFlow<List<CustomCommandItem>>(emptyList())
    val commands: StateFlow<List<CustomCommandItem>> = _commands.asStateFlow()

    init {
        val loaded = loadFromDisk()
        _commands.value = if (loaded.isEmpty() && !storageFile.exists()) {
            defaultStarterCommands().also { saveSync(it) }
        } else {
            loaded
        }
    }

    fun matchCommand(userInput: String): CustomCommandItem? {
        val normalized = userInput.trim().lowercase()
            .replace(Regex("""[.!?]+$"""), "")
            .trim()
        if (normalized.isBlank()) return null
        return _commands.value.firstOrNull { cmd ->
            val trigger = cmd.triggerPhrase.trim().lowercase()
            normalized == trigger || normalized.startsWith("$trigger ")
        }
    }

    suspend fun addCommand(
        triggerPhrase: String,
        description: String,
        actionType: CustomCommandActionType,
        actionPayload: String = "",
        studyDurationMinutes: Int = 60
    ): CustomCommandItem {
        val item = CustomCommandItem(
            triggerPhrase = triggerPhrase.trim(),
            description = description.trim().ifBlank { actionType.label },
            actionType = actionType,
            actionPayload = actionPayload.trim(),
            studyDurationMinutes = studyDurationMinutes.coerceIn(10, 240)
        )
        val updated = listOf(item) + _commands.value
        _commands.value = updated
        saveToDisk(updated)
        return item
    }

    suspend fun updateCommand(
        id: String,
        triggerPhrase: String,
        description: String,
        actionType: CustomCommandActionType,
        actionPayload: String,
        studyDurationMinutes: Int
    ) {
        val updated = _commands.value.map { cmd ->
            if (cmd.id == id) {
                cmd.copy(
                    triggerPhrase = triggerPhrase.trim().ifBlank { cmd.triggerPhrase },
                    description = description.trim().ifBlank { cmd.description },
                    actionType = actionType,
                    actionPayload = actionPayload.trim(),
                    studyDurationMinutes = studyDurationMinutes.coerceIn(10, 240)
                )
            } else cmd
        }
        _commands.value = updated
        saveToDisk(updated)
    }

    suspend fun deleteCommand(id: String) {
        val updated = _commands.value.filterNot { it.id == id }
        _commands.value = updated
        saveToDisk(updated)
    }

    private fun defaultStarterCommands(): List<CustomCommandItem> = listOf(
        CustomCommandItem(
            id = "cmd_study_time",
            triggerPhrase = "Study time",
            description = "Opens Study Mode, starts a 60-minute focus session, and enables Focus UI",
            actionType = CustomCommandActionType.OPEN_STUDY_MODE,
            actionPayload = "Focused Study",
            studyDurationMinutes = 60
        ),
        CustomCommandItem(
            id = "cmd_good_night",
            triggerPhrase = "Good night Mikasa",
            description = "Shows tomorrow's plan, reads pending reminders, and gives a warm good-night reply",
            actionType = CustomCommandActionType.SHOW_TOMORROW_PLAN,
            actionPayload = "Good night Avinash! Kal ke liye tayyari ready hai — acchi neend lena."
        )
    )

    private fun loadFromDisk(): List<CustomCommandItem> {
        return try {
            if (!storageFile.exists()) return emptyList()
            val array = JSONArray(storageFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val action = runCatching {
                        CustomCommandActionType.valueOf(obj.getString("actionType"))
                    }.getOrDefault(CustomCommandActionType.SEND_PROMPT)
                    add(
                        CustomCommandItem(
                            id = obj.getString("id"),
                            triggerPhrase = obj.getString("triggerPhrase"),
                            description = obj.optString("description", ""),
                            actionType = action,
                            actionPayload = obj.optString("actionPayload", ""),
                            studyDurationMinutes = obj.optInt("studyDurationMinutes", 60),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveSync(items: List<CustomCommandItem>) {
        try {
            storageFile.parentFile?.mkdirs()
            storageFile.writeText(toJson(items).toString())
        } catch (_: Exception) {
        }
    }

    private suspend fun saveToDisk(items: List<CustomCommandItem>) {
        withContext(Dispatchers.IO) { saveSync(items) }
    }

    private fun toJson(items: List<CustomCommandItem>): JSONArray {
        val array = JSONArray()
        items.forEach { cmd ->
            array.put(
                JSONObject().apply {
                    put("id", cmd.id)
                    put("triggerPhrase", cmd.triggerPhrase)
                    put("description", cmd.description)
                    put("actionType", cmd.actionType.name)
                    put("actionPayload", cmd.actionPayload)
                    put("studyDurationMinutes", cmd.studyDurationMinutes)
                    put("createdAtMillis", cmd.createdAtMillis)
                }
            )
        }
        return array
    }
}
