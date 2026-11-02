package com.example.notifvoice.data.settings

import android.content.Context
import com.example.notifvoice.diagnostics.DiagnosticEvent
import com.example.notifvoice.diagnostics.DiagnosticEventCodec
import com.example.notifvoice.diagnostics.DiagnosticsPersistence

/**
 * Keeps the diagnostics log in a small SharedPreferences file so the reason a notification
 * was not read is still visible after the process was killed and started again.
 */
class SharedPreferencesDiagnosticsPersistence(context: Context) : DiagnosticsPersistence {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun load(): List<DiagnosticEvent> =
        runCatching { DiagnosticEventCodec.decode(preferences.getString(KEY_EVENTS, null)) }
            .getOrDefault(emptyList())

    override fun save(events: List<DiagnosticEvent>) {
        runCatching {
            preferences.edit()
                .putString(KEY_EVENTS, DiagnosticEventCodec.encode(events))
                .apply()
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "diagnostics"
        const val KEY_EVENTS = "events"
    }
}
