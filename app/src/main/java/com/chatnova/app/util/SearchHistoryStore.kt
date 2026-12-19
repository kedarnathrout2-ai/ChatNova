package com.chatnova.app.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONException

/** Keeps search history on the device, one list per signed-in user. */
class SharedPrefsHistoryStore(context: Context, private val key: String) : HistoryStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index -> array.getString(index) }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    override fun write(items: List<String>) {
        prefs.edit().putString(key, JSONArray(items).toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "chatnova_search"
    }
}
