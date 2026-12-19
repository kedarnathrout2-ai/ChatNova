package com.chatnova.app.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Remembers the theme choice on this device. Call [init] once from the Application. */
object ThemePrefs {
    private const val PREFS_NAME = "chatnova_prefs"
    private const val KEY_THEME = "theme_mode"

    private val modeState = MutableStateFlow(ThemeMode.SYSTEM)
    val mode: StateFlow<ThemeMode> = modeState.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val stored = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = stored
        modeState.value = ThemeMode.entries.firstOrNull { it.name == stored.getString(KEY_THEME, null) }
            ?: ThemeMode.SYSTEM
    }

    fun set(mode: ThemeMode) {
        modeState.value = mode
        prefs?.edit()?.putString(KEY_THEME, mode.name)?.apply()
    }
}
