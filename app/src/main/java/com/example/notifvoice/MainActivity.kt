package com.example.notifvoice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifvoice.ui.main.MainRoute
import com.example.notifvoice.ui.main.MainViewModel
import com.example.notifvoice.ui.theme.NotifVoiceTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as NotifVoiceApp).container

        setContent {
            NotifVoiceTheme {
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModel.factory(
                        installedAppsRepository = container.installedAppsRepository,
                        appFilterRepository = container.appFilterRepository,
                        speechAnnouncer = container.speechAnnouncer,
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
