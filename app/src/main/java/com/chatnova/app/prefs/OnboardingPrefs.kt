package com.chatnova.app.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers whether the first-launch feature tour was finished on this device.
 * Call [init] once from the Application. The tour can be opened again from Settings with [open].
 */
object OnboardingPrefs {
    private const val PREFS_NAME = "chatnova_prefs"
    private const val KEY_SEEN = "onboarding_seen"

    private val showState = MutableStateFlow(false)
    val showTour: StateFlow<Boolean> = showState.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val stored = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = stored
        showState.value = !stored.getBoolean(KEY_SEEN, false)
    }

    /** Closes the tour and remembers that it was seen, so it is not shown again on the next launch. */
    fun finish() {
        showState.value = false
        prefs?.edit()?.putBoolean(KEY_SEEN, true)?.apply()
    }

    /** Opens the tour again, for example from Settings. */
    fun open() {
        showState.value = true
    }
}
