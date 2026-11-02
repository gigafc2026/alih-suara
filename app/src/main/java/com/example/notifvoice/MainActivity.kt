package com.example.notifvoice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifvoice.ui.crash.CrashReportScreen
import com.example.notifvoice.ui.main.MainRoute
import com.example.notifvoice.ui.main.MainViewModel
import com.example.notifvoice.ui.theme.NotifVoiceTheme
import com.example.notifvoice.util.CrashReporter

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Show the previous crash (if any) before touching the container, because a broken
        // dependency graph would otherwise crash again without telling the user why.
        val crashReport = if (savedInstanceState == null) CrashReporter.lastReport(this) else null
        if (crashReport != null) {
            setContent {
                NotifVoiceTheme {
                    CrashReportScreen(
                        report = crashReport,
                        onDismiss = {
                            CrashReporter.clear(this)
                            recreate()
                        },
                    )
                }
            }
            return
        }

        val container = (application as NotifVoiceApp).container

        setContent {
            NotifVoiceTheme {
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModel.factory(
                        installedAppsRepository = container.installedAppsRepository,
                        appFilterRepository = container.appFilterRepository,
                        speechAnnouncer = container.speechAnnouncer,
                        diagnostics = container.diagnostics,
                    ),
                )

                MainRoute(
                    viewModel = viewModel,
                    onTestSpeech = {
                        container.speechAnnouncer.announce(
                            title = getString(R.string.app_name),
                            message = getString(R.string.test_speech_body),
                            appLabel = getString(R.string.app_name),
                        )
                    },
                )
            }
        }
    }
}
