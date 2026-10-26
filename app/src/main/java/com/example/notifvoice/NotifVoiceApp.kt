package com.example.notifvoice

import android.app.Application
import com.example.notifvoice.di.AppContainer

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
        container = AppContainer(this)
    }
}
