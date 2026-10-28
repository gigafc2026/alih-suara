package com.example.notifvoice.speech

/**
 * Persistent record of the notifications that have already been read aloud.
 *
 * Android re-delivers every notification still sitting in the shade whenever the listener
 * service is created again (system rebind, process restart, reboot, toggling notification
 * access). Those notifications were already spoken once, so a purely in-memory guard is
 * not enough: the ledger survives restarts.
 *
 * A notification is identified by its [android.service.notification.StatusBarNotification.key],
 * which stays stable while the notification lives in the shade, plus a signature of the text
 * that was read. Consequences:
 *  - the same key with the same text is never spoken twice, no matter how much later;
 *  - the same key with *different* text (a chat notification gaining a new message) is new
 *    content and is read again;
 *  - [forget] is called when the owner dismisses or taps the notification, so an identical
 *    later notification (say, a recurring reminder) is read again.
 *
 * The ledger is bounded by [maxEntries] in insertion order, so it cannot grow without limit.
 */
class SpokenNotificationLedger(
    private val store: NotificationLedgerStore,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {

    private val lock = Any()

    /** Insertion-ordered so the oldest key is evicted first when the cap is reached. */
    private val entries: LinkedHashMap<String, String> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LinkedHashMap<String, String>().apply {
            store.read().forEach { (key, signature) ->
                if (key.isNotBlank() && signature.isNotBlank()) put(key, signature)
            }
        }
    }

    /**
     * Returns true when this notification content has not been read yet, and records it when
     * it has not. [signature] must come from [notificationContentSignature].
     */
    fun shouldSpeak(key: String, signature: String): Boolean {
        if (key.isBlank()) return true
        synchronized(lock) {
            val alreadySpoken = entries[key] == signature
            if (!alreadySpoken) record(key, signature)
            return !alreadySpoken
        }
    }

    /** Marks a notification as read without speaking it. Used to baseline the existing shade. */
    fun markAsSeen(key: String, signature: String) {
        if (key.isBlank()) return
        synchronized(lock) { record(key, signature) }
    }

    /** Forgets a notification after the owner dismissed/opened it, so a later post is new. */
    fun forget(key: String) {
        if (key.isBlank()) return
        synchronized(lock) {
            if (entries.remove(key) != null) persist()
        }
    }

    private fun record(key: String, signature: String) {
        entries.remove(key) // re-insert so the newest entry is the most recently used
        entries[key] = signature

        while (entries.size > maxEntries) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }

        persist()
    }

    private fun persist() {
        // A failed write must never break speech; the worst case is one duplicated reading.
        runCatching { store.write(entries.toMap()) }
    }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 200
    }
}

/**
 * Storage behind [SpokenNotificationLedger]. Kept as an interface so the ledger stays free of
 * Android APIs and can be unit-tested with an in-memory fake.
 */
interface NotificationLedgerStore {
    fun read(): Map<String, String>

    fun write(entries: Map<String, String>)
}

/**
 * Signature of the readable part of a notification. `String.hashCode()` is specified by the
 * JVM, so the value is identical across process restarts.
 */
fun notificationContentSignature(title: String?, body: String?): String {
    val titleHash = title.orEmpty().trim().hashCode()
    val bodyHash = body.orEmpty().trim().hashCode()
    return "$titleHash:$bodyHash"
}
