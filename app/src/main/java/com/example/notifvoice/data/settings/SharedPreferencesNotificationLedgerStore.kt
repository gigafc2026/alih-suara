package com.example.notifvoice.data.settings

import android.content.Context
import com.example.notifvoice.speech.NotificationLedgerCodec
import com.example.notifvoice.speech.NotificationLedgerStore

/**
 * Keeps the spoken-notification ledger in a tiny SharedPreferences file.
 *
 * The whole ledger is stored as one string (see [NotificationLedgerCodec]) because the entries
 * are a bounded, ordered set. `apply()` writes in the background, which is enough for a value
 * that only prevents a repeated announcement.
 */
class SharedPreferencesNotificationLedgerStore(context: Context) : NotificationLedgerStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun read(): Map<String, String> =
        NotificationLedgerCodec.decode(preferences.getString(KEY_ENTRIES, null))

    override fun write(entries: Map<String, String>) {
        preferences.edit()
            .putString(KEY_ENTRIES, NotificationLedgerCodec.encode(entries))
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "spoken_notifications"
        const val KEY_ENTRIES = "entries"
    }
}
