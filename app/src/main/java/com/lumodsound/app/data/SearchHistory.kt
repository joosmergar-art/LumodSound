package com.lumodsound.app.data

import android.content.Context
import org.json.JSONArray

/** Últimas búsquedas, la más reciente primero (se guardan en preferencias). */
object SearchHistory {
    private const val PREFS = "search_history"
    private const val KEY = "items"
    private const val MAX = 12

    fun load(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return load(context)
        return save(context, listOf(q) + load(context).filterNot { it.equals(q, ignoreCase = true) })
    }

    fun remove(context: Context, query: String): List<String> =
        save(context, load(context).filterNot { it == query })

    fun clear(context: Context) {
        save(context, emptyList())
    }

    private fun save(context: Context, items: List<String>): List<String> {
        val kept = items.take(MAX)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, JSONArray(kept).toString()).apply()
        return kept
    }
}
