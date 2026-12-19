package com.chatnova.app.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Finds the Activity hosting this context (needed by phone verification). Null if there is none. */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
