package com.example.notifvoice

import android.app.Application
import com.example.notifvoice.di.AppContainer
import com.example.notifvoice.util.CrashReporter

/**
 * Application entry point. Owns the manual dependency-injection container so that
 * the UI layer and the [com.example.notifvoice.service.NotifVoiceListenerService]
 * share a single database and a single Text-to-Speech engine.
 */
class NotifVoiceApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Installed first so a crash anywhere below is written to disk and shown on the next
        // launch instead of disappearing with the process.
        CrashReporter.install(this)
        container = AppContainer(this)
    }
}
