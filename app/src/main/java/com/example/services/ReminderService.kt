package com.example.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.types.ReminderItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

data class ReminderNotificationStatus(
    val postedNotification: Boolean,
    val note: String
)

/**
 * Play-Policy-compliant local reminder manager.
 * Uses local persistent storage + optional POST_NOTIFICATIONS preview (no exact-alarm permission abuse).
 */
class ReminderService(
    private val context: Context
) {
    private val storageFile = File(context.filesDir, "mikasa_reminders.json")
    private val _reminders = MutableStateFlow<List<ReminderItem>>(emptyList())
    val reminders: StateFlow<List<ReminderItem>> = _reminders.asStateFlow()

    init {
        _reminders.value = loadFromDisk()
    }

    suspend fun createReminder(
        title: String,
        notes: String = "",
        scheduledTimeLabel: String = "Today • 07:00 PM",
        scheduledAtMillis: Long = System.currentTimeMillis() + 3600_000L,
        repeatLabel: String = "Once"
    ): ReminderItem {
        val item = ReminderItem(
            title = title.trim().ifBlank { "Study Reminder" },
            notes = notes.trim(),
            scheduledTimeLabel = scheduledTimeLabel.trim().ifBlank { "Today • 07:00 PM" },
            scheduledAtMillis = scheduledAtMillis,
            repeatLabel = repeatLabel.trim().ifBlank { "Once" }
        )
        val updated = listOf(item) + _reminders.value
        _reminders.value = updated
        saveToDisk(updated)
        return item
    }

    suspend fun createFromNaturalCommand(rawInput: String): ReminderItem {
        val parsed = parseNaturalReminder(rawInput)
        return createReminder(
            title = parsed.title,
            notes = parsed.notes,
            scheduledTimeLabel = parsed.timeLabel,
            scheduledAtMillis = parsed.scheduledMillis,
            repeatLabel = parsed.repeatLabel
        )
    }

    suspend fun updateReminder(
        id: String,
        title: String,
        notes: String,
        scheduledTimeLabel: String,
        repeatLabel: String
    ) {
        val updated = _reminders.value.map { item ->
            if (item.id == id) {
                item.copy(
                    title = title.trim().ifBlank { item.title },
                    notes = notes.trim(),
                    scheduledTimeLabel = scheduledTimeLabel.trim().ifBlank { item.scheduledTimeLabel },
                    repeatLabel = repeatLabel.trim().ifBlank { item.repeatLabel }
                )
            } else item
        }
        _reminders.value = updated
        saveToDisk(updated)
    }

    suspend fun toggleCompleted(id: String) {
        val updated = _reminders.value.map {
            if (it.id == id) it.copy(isCompleted = !it.isCompleted) else it
        }
        _reminders.value = updated
        saveToDisk(updated)
    }

    suspend fun deleteReminder(id: String) {
        val updated = _reminders.value.filterNot { it.id == id }
        _reminders.value = updated
        saveToDisk(updated)
    }

    fun getPendingRemindersSummary(): String {
        val pending = _reminders.value.filter { !it.isCompleted }
        if (pending.isEmpty()) return "Abhi koi pending reminder nahi hai."
        return pending.take(5).joinToString("\n") {
            "• ${it.title} (${it.scheduledTimeLabel})"
        }
    }

    fun tryPostReminderNotification(item: ReminderItem): ReminderNotificationStatus {
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!hasPermission) {
            return ReminderNotificationStatus(
                postedNotification = false,
                note = "In-app reminder saved. Background system alerts ke liye Notification permission allow karein."
            )
        }

        return try {
            ensureNotificationChannel()
            val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Mikasa Reminder: ${item.title}")
                .setContentText(item.scheduledTimeLabel)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(item.id.hashCode(), notification)
            ReminderNotificationStatus(
                postedNotification = true,
                note = "Reminder saved aur notification preview post kar diya gaya."
            )
        } catch (_: Exception) {
            ReminderNotificationStatus(
                postedNotification = false,
                note = "In-app reminder saved."
            )
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (manager?.getNotificationChannel(REMINDER_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    "Mikasa Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "In-app reminders and study alerts from Mikasa AI"
                }
                manager?.createNotificationChannel(channel)
            }
        }
    }

    data class ParsedReminderSpec(
        val title: String,
        val notes: String,
        val timeLabel: String,
        val scheduledMillis: Long,
        val repeatLabel: String
    )

    fun parseNaturalReminder(rawInput: String): ParsedReminderSpec {
        val text = rawInput.trim()
        val lower = text.lowercase()

        val isTomorrow = lower.contains("kal") || lower.contains("tomorrow")
        val isDaily = lower.contains("daily") || lower.contains("roz") || lower.contains("har roz")

        val hourRegex = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?\b""", RegexOption.IGNORE_CASE)
        val match = hourRegex.find(text)
        var hour = match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = match?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val meridiem = match?.groupValues?.getOrNull(3)?.lowercase().orEmpty()

        if (meridiem == "pm" && hour in 1..11) hour += 12
        if ((lower.contains("shaam") || lower.contains("evening") || lower.contains("raat")) && hour in 1..11) {
            hour += 12
        }

        val cal = Calendar.getInstance().apply {
            if (isTomorrow) add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }

        val dayLabel = if (isTomorrow) "Tomorrow" else if (isDaily) "Daily" else "Today"
        val displayHour = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
        val amPm = if (hour >= 12) "PM" else "AM"
        val timeLabel = "$dayLabel • %02d:%02d %s".format(displayHour, minute, amPm)

        var cleanedTitle = text
            .replace(Regex("""(?i)\b(mujhe|please|mikasa|kal|tomorrow|aaj|today|roz|daily)\b"""), " ")
            .replace(Regex("""\b\d{1,2}(:\d{2})?\s*(am|pm|baje)?\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""(?i)(yaad dilana|yaad dila dena|yaad dila|remind me to|remind me|set reminder|create reminder|reminder laga|ke liye|ko)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replaceFirstChar { it.uppercase() }

        if (cleanedTitle.length < 3) {
            cleanedTitle = "Scheduled Reminder"
        }

        return ParsedReminderSpec(
            title = cleanedTitle,
            notes = "Created from: \"$text\"",
            timeLabel = timeLabel,
            scheduledMillis = cal.timeInMillis,
            repeatLabel = if (isDaily) "Daily" else "Once"
        )
    }

    private fun loadFromDisk(): List<ReminderItem> {
        return try {
            if (!storageFile.exists()) return emptyList()
            val array = JSONArray(storageFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        ReminderItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            notes = obj.optString("notes", ""),
                            scheduledTimeLabel = obj.optString("scheduledTimeLabel", "Today"),
                            scheduledAtMillis = obj.optLong("scheduledAtMillis", System.currentTimeMillis()),
                            repeatLabel = obj.optString("repeatLabel", "Once"),
                            isCompleted = obj.optBoolean("isCompleted", false),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun saveToDisk(items: List<ReminderItem>) {
        withContext(Dispatchers.IO) {
            try {
                storageFile.parentFile?.mkdirs()
                val array = JSONArray()
                items.forEach { item ->
                    array.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("title", item.title)
                            put("notes", item.notes)
                            put("scheduledTimeLabel", item.scheduledTimeLabel)
                            put("scheduledAtMillis", item.scheduledAtMillis)
                            put("repeatLabel", item.repeatLabel)
                            put("isCompleted", item.isCompleted)
                            put("createdAtMillis", item.createdAtMillis)
                        }
                    )
                }
                storageFile.writeText(array.toString())
            } catch (_: Exception) {
                // Resilient local persistence
            }
        }
    }

    companion object {
        private const val REMINDER_CHANNEL_ID = "mikasa_reminders_channel"
    }
}
