package com.chatnova.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Short times for chat bubbles and the chat list. Returns "" when there is no time yet. */
object TimeFormat {

    /** "3:05 PM" for a message sent today, otherwise "14 Dec". */
    fun listTime(ms: Long?, now: Long = System.currentTimeMillis()): String {
        if (ms == null) return ""
        return if (sameDay(ms, now)) clock(ms) else SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
    }

    fun clock(ms: Long?): String {
        if (ms == null) return ""
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms))
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }
}
