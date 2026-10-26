package com.example.notifvoice.speech

/**
 * Decides whether a notification fingerprint should be spoken.
 *
 * Android re-posts notifications for trivial updates (e.g. a chat notification while a
 * second message arrives in another chat). Speaking every re-post would be unbearable,
 * so identical content is suppressed for [windowMillis]. The backing map is an
 * access-ordered LRU with a hard [maxEntries] bound so it cannot grow forever.
 *
 * The clock is injectable to keep this class free of Android APIs and unit-testable.
 */
class NotificationSpeechGate(
    private val windowMillis: Long,
    private val maxEntries: Int,
    private val clockMillis: () -> Long,
) {

    private val recent = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>): Boolean =
            size > maxEntries
    }

    /** Returns true when this fingerprint may be spoken now, and records the attempt. */
    fun shouldSpeak(fingerprint: String): Boolean {
        val now = clockMillis()
        return synchronized(recent) {
            val lastSpokenAt = recent[fingerprint]
            if (lastSpokenAt != null && now - lastSpokenAt < windowMillis) {
                false
            } else {
                recent[fingerprint] = now
                true
            }
        }
    }

    fun clear() {
        synchronized(recent) { recent.clear() }
    }
}
