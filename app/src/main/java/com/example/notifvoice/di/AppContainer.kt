package com.example.notifvoice.di

import android.content.Context
import com.example.notifvoice.data.local.NotifVoiceDatabase
import com.example.notifvoice.data.repository.AppFilterRepository
import com.example.notifvoice.data.repository.InstalledAppsRepository
import com.example.notifvoice.data.settings.VoicePreferences
import com.example.notifvoice.speech.SpeechAnnouncer

/**
 * Very small manual dependency-injection container.
 *
 * Everything is lazily created and process-scoped, which is exactly what we need:
 * the notification listener service and the UI must observe the same Room database
 * and speak through the same TTS engine.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    private val database: NotifVoiceDatabase by lazy {
        NotifVoiceDatabase.getInstance(appContext)
    }

    val appFilterRepository: AppFilterRepository by lazy {
        AppFilterRepository(database.enabledAppDao())
    }

    val installedAppsRepository: InstalledAppsRepository by lazy {
        InstalledAppsRepository(
            packageManager = appContext.packageManager,
            ownPackageName = appContext.packageName,
        )
    }

    val voicePreferences: VoicePreferences by lazy {
        VoicePreferences(appContext)
    }

    val speechAnnouncer: SpeechAnnouncer by lazy {
        SpeechAnnouncer(appContext, voicePreferences)
    }
}
