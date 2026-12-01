package com.example.services

import android.content.Context
import com.example.types.MemoryItem
import com.example.types.MemoryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Modular local persistent storage for Mikasa AI Smart Memory.
 * Handles JSON persistence, search, updates, contradictory preference replacement, and export.
 */
class MemoryStore(
    context: Context,
    fileName: String = "mikasa_session_memory.json"
) {
    private val storageFile = File(context.filesDir, fileName)

    fun loadAll(): List<MemoryItem> {
        return try {
            if (!storageFile.exists()) return emptyList()
            val text = storageFile.readText()
            if (text.isBlank()) return emptyList()
            val array = JSONArray(text)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val type = MemoryType.fromStoredName(obj.optString("type", ""))
                    val created = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    val updated = obj.optLong("updatedAtMillis", created)
                    val prefKey = obj.optString("preferenceKey", "").ifBlank { null }
                    add(
                        MemoryItem(
                            id = obj.getString("id"),
                            type = type,
                            content = obj.getString("content"),
                            preferenceKey = prefKey,
                            createdAtMillis = created,
                            updatedAtMillis = updated,
                            isPinned = obj.optBoolean("isPinned", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveAll(items: List<MemoryItem>): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                storageFile.parentFile?.mkdirs()
                val array = JSONArray()
                items.forEach { item ->
                    array.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("type", item.type.name)
                            put("content", item.content)
                            put("preferenceKey", item.preferenceKey ?: "")
                            put("createdAtMillis", item.createdAtMillis)
                            put("updatedAtMillis", item.updatedAtMillis)
                            put("isPinned", item.isPinned)
                        }
                    )
                }
                storageFile.writeText(array.toString())
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun clear(): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                if (storageFile.exists()) storageFile.delete()
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun search(
        items: List<MemoryItem>,
        query: String,
        filterType: MemoryType? = null
    ): List<MemoryItem> {
        val q = query.trim().lowercase()
        return items.filter { item ->
            val typeMatch = filterType == null || item.type == filterType
            val queryMatch = q.isEmpty() ||
                item.content.lowercase().contains(q) ||
                item.type.label.lowercase().contains(q)
            typeMatch && queryMatch
        }
    }

    fun exportAsText(items: List<MemoryItem>): String {
        if (items.isEmpty()) return "Mikasa AI Memory Export: No saved memories."
        return buildString {
            appendLine("=== Mikasa AI Exported Memories (${items.size}) ===")
            items.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. [${item.type.label}] ${item.content}")
            }
        }.trim()
    }
}
