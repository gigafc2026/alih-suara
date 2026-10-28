package com.example.notifvoice.util

import android.os.Looper
import com.example.notifvoice.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CrashReporterTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun reset() {
        CrashReporter.clear(context)
    }

    @Test
    fun `saved report contains the exception, the version and the device`() {
        CrashReporter.save(context, IllegalStateException("boom saat start"))

        val report = CrashReporter.lastReport(context)
        assertNotNull(report)
        assertTrue(report!!.contains("IllegalStateException"))
        assertTrue(report.contains("boom saat start"))
        assertTrue(report.contains("Android:"))
        assertTrue(report.contains("Aplikasi:"))
    }

    @Test
    fun `report survives until it is cleared`() {
        CrashReporter.save(context, RuntimeException("sekali saja"))

        assertNotNull(CrashReporter.lastReport(context))
        CrashReporter.clear(context)
        assertNull(CrashReporter.lastReport(context))
    }

    @Test
    fun `main activity shows the report instead of crashing again`() {
        CrashReporter.save(context, IllegalStateException("startup failure"))

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(activity.get().isFinishing)
        // The report is only cleared when the user dismisses it.
        assertNotNull(CrashReporter.lastReport(context))
    }
}
