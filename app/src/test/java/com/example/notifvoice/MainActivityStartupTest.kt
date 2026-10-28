package com.example.notifvoice

import android.os.Looper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Covers the oldest supported release (API 26) up to a current version, because launch-time
// crashes are often an API-level problem that only shows up on one of these.
@Config(sdk = [26, 30, 31, 33])
class MainActivityStartupTest {

    @Test
    fun `application container is created`() {
        val app = RuntimeEnvironment.getApplication() as NotifVoiceApp

        assertNotNull(app.container)
        assertNotNull(app.container.appFilterRepository)
        assertNotNull(app.container.installedAppsRepository)
        assertNotNull(app.container.speechAnnouncer)
    }

    @Test
    fun `main activity launches and composes without crashing`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()
        assertNotNull(activity)
        assertFalse(activity.isFinishing)
    }
}
