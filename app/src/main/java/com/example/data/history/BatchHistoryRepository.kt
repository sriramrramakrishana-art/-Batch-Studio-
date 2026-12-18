package com.example.data.history

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BatchHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.batchStudioDataStore by preferencesDataStore(name = "batch_studio_prefs")

class BatchHistoryRepository(private val context: Context) {
    private val historyKey = stringPreferencesKey("batch_history_json")

    val historyFlow: Flow<List<BatchHistoryEntry>> = context.batchStudioDataStore.data.map { prefs ->
        val raw = prefs[historyKey] ?: return@map emptyList()
        parseHistory(raw)
    }

    suspend fun addEntry(entry: BatchHistoryEntry) {
        context.batchStudioDataStore.edit { prefs ->
            val current = parseHistory(prefs[historyKey].orEmpty())
            val updated = (listOf(entry) + current).take(20)
            prefs[historyKey] = serializeHistory(updated)
        }
    }

    suspend fun clearHistory() {
        context.batchStudioDataStore.edit { prefs ->
            prefs.remove(historyKey)
        }
    }

    private fun parseHistory(raw: String): List<BatchHistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                val pathsJson = obj.optJSONArray("outputPaths") ?: JSONArray()
                val paths = (0 until pathsJson.length()).map { pIdx -> pathsJson.getString(pIdx) }
                BatchHistoryEntry(
                    id = obj.getString("id"),
                    timestampMillis = obj.getLong("timestampMillis"),
                    operationLabel = obj.getString("operationLabel"),
                    backdropLabel = obj.getString("backdropLabel"),
                    aspectLabel = obj.getString("aspectLabel"),
                    itemCount = obj.getInt("itemCount"),
                    outputPaths = paths,
                    usedGeminiAi = obj.optBoolean("usedGeminiAi", obj.optBoolean("isPreviewMode", false))
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeHistory(entries: List<BatchHistoryEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("timestampMillis", entry.timestampMillis)
                put("operationLabel", entry.operationLabel)
                put("backdropLabel", entry.backdropLabel)
                put("aspectLabel", entry.aspectLabel)
                put("itemCount", entry.itemCount)
                put("outputPaths", JSONArray(entry.outputPaths))
                put("usedGeminiAi", entry.usedGeminiAi)
            }
            array.put(obj)
        }
        return array.toString()
    }
}
