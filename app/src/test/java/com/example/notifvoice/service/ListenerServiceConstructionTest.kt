package com.example.notifvoice.service

import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ListenerServiceConstructionTest {

    /**
     * Mirrors `ActivityThread.handleCreateService`: the system builds the instance with
     * `Class.newInstance()` and attaches the base `Context` afterwards. Touching
     * `applicationContext` from a property initializer crashed with a `NullPointerException`
     * on a Galaxy S10 (Android 12) before this was made lazy.
     */
    @Test
    fun `constructing the service before its context is attached does not crash`() {
        val service = NotifVoiceListenerService::class.java.getDeclaredConstructor().newInstance()

        assertNotNull(service)
    }

    @Test
    fun `the service still starts and initialises its ledger after attach`() {
        val controller = Robolectric.buildService(NotifVoiceListenerService::class.java).create()

        assertNotNull(controller.get())
        // Exercises the lazy ledger (SharedPreferences store) that needs an attached context.
        controller.get().onListenerConnected()
        controller.destroy()
    }
}
