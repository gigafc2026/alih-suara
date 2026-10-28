package com.example.notifvoice.speech

/**
 * Text format used to store [SpokenNotificationLedger] entries.
 *
 * One record per line: `<notification key>\u0001<content signature>`. A notification key is
 * `user|package|id|tag|uid`, so it can never contain the unit separator or a newline — the
 * format needs no escaping.
 */
object NotificationLedgerCodec {

    private const val FIELD_SEPARATOR = '\u0001'
    private const val RECORD_SEPARATOR = '\n'

    fun encode(entries: Map<String, String>): String =
        entries.entries
            .filter { (key, signature) -> key.isNotBlank() && signature.isNotBlank() }
            .joinToString(separator = RECORD_SEPARATOR.toString()) { (key, signature) ->
                "$key$FIELD_SEPARATOR$signature"
            }

    fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrEmpty()) return emptyMap()

        val entries = LinkedHashMap<String, String>()
        for (record in raw.split(RECORD_SEPARATOR)) {
            if (record.isEmpty()) continue
            val separatorIndex = record.lastIndexOf(FIELD_SEPARATOR)
            if (separatorIndex <= 0 || separatorIndex == record.lastIndex) continue
            entries[record.substring(0, separatorIndex)] = record.substring(separatorIndex + 1)
        }
        return entries
    }
}
