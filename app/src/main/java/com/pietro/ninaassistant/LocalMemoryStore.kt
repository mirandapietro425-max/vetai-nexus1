package com.pietro.ninaassistant

import android.content.Context
import org.json.JSONArray

/** Memória explícita e local. Nada é enviado para servidores. */
class LocalMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("nina_local_memory", Context.MODE_PRIVATE)

    @Synchronized fun remember(value: String): Boolean {
        val clean = value.trim().take(240)
        if (clean.length < 3) return false
        val items = memories().toMutableList()
        if (items.none { it.equals(clean, ignoreCase = true) }) items.add(clean)
        prefs.edit().putString("memories", JSONArray(items.takeLast(100)).toString()).apply()
        return true
    }

    @Synchronized fun memories(): List<String> {
        val raw = prefs.getString("memories", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
        } catch (_: Exception) { emptyList() }
    }

    @Synchronized fun search(query: String): List<String> {
        val terms = query.lowercase().split(Regex("\\W+")).filter { it.length > 2 }
        if (terms.isEmpty()) return memories().takeLast(5).reversed()
        return memories().filter { item -> terms.any { item.lowercase().contains(it) } }.takeLast(5).reversed()
    }

    @Synchronized fun forgetAll() { prefs.edit().remove("memories").apply() }
}
