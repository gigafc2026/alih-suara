package com.example.notifvoice.service

import android.app.Notification
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.notifvoice.NotifVoiceApp
import com.example.notifvoice.data.repository.AppFilterRepository
import com.example.notifvoice.speech.NotificationSpeechGate
import com.example.notifvoice.speech.SpeechAnnouncer
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reads every incoming notification posted by the system.
 *
 * Flow of one notification:
 *  1. Drop noise (own app, group summaries, ongoing/progress notifications, empty bodies).
 *  2. Keep a small "recently spoken" map so updates to the same notification are not
 *     read twice within a few seconds, while genuinely new messages are still spoken.
 *  3. Look the package up in the Room-backed enabled set.
 *  4. Hand title + body to [SpeechAnnouncer].
 */
class NotifVoiceListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var appFilterRepository: AppFilterRepository
    private lateinit var speechAnnouncer: SpeechAnnouncer

    /**
     * Cached copy of the enabled package names. `null` means "not loaded yet"; the first
     * notification then suspends until the database answers instead of dropping the event.
     */
    @Volatile
    private var enabledPackages: Set<String>? = null

    private val appLabelCache = ConcurrentHashMap<String, String>()

    private val speechGate = NotificationSpeechGate(
        windowMillis = DEDUPE_WINDOW_MS,
        maxEntries = MAX_TRACKED_NOTIFICATIONS,
        clockMillis = { SystemClock.elapsedRealtime() },
    )

    override fun onCreate() {
        super.onCreate()
        val container = (application as NotifVoiceApp).container
        appFilterRepository = container.appFilterRepository
        speechAnnouncer = container.speechAnnouncer

        serviceScope.launch {
            appFilterRepository.enabledPackages.collect { packages ->
                enabledPackages = packages
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "Notification listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "Notification listener disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val notification = statusBarNotification.notification ?: return

        if (statusBarNotification.packageName == packageName) return // our own notifications
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (statusBarNotification.isOngoing) return // progress bars, media players, calls

        val extras = notification.extras ?: return
        val title = extractTitle(extras)
        val body = extractBody(extras) ?: return // nothing readable in this notification

        val fingerprint = "${statusBarNotification.key}|${title.hashCode()}|${body.hashCode()}"
        if (!speechGate.shouldSpeak(fingerprint)) return

        serviceScope.launch {
            val enabled = enabledPackages
                ?: appFilterRepository.enabledPackages.first().also { enabledPackages = it }
            if (statusBarNotification.packageName !in enabled) return@launch

            speechAnnouncer.announce(
                title = title,
                message = body,
                appLabel = appLabelFor(statusBarNotification.packageName),
            )
        }
    }

    private fun extractTitle(extras: Bundle): String? =
        extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

    private fun extractBody(extras: Bundle): String? {
        val singleTextCandidates = listOf(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT),
        )
        for (candidate in singleTextCandidates) {
            val text = candidate?.toString()?.trim()
            if (!text.isNullOrEmpty()) return text
        }

        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { line ->
                line?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
            ?.takeIf { it.isNotEmpty() }

        return lines?.joinToString(separator = ". ")
    }

    private fun appLabelFor(packageName: String): String {
        appLabelCache[packageName]?.let { return it }

        val label = runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: packageName

        appLabelCache[packageName] = label
        return label
    }

    private companion object {
        const val TAG = "AlihSuaraService"
        const val DEDUPE_WINDOW_MS = 4_000L
        const val MAX_TRACKED_NOTIFICATIONS = 50
    }
}
