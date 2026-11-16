package mana.mobile.app

import android.os.Build

actual fun deviceModel(): String? = listOf(Build.MANUFACTURER, Build.MODEL)
    .filter { !it.isNullOrBlank() }
    .joinToString(" ")
    .take(100)
    .ifBlank { null }
