package com.example.notifvoice.ui.main

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifvoice.diagnostics.DiagnosticAction
import com.example.notifvoice.diagnostics.DiagnosticIssue
import com.example.notifvoice.diagnostics.DiagnosticsChecker
import com.example.notifvoice.diagnostics.DiagnosticsInput
import com.example.notifvoice.util.BatteryOptimizations
import com.example.notifvoice.util.NotificationPermissions
import com.example.notifvoice.util.TtsSettings

@Composable
fun MainRoute(
    viewModel: MainViewModel,
    onTestSpeech: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnosticsState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasNotificationAccess by remember {
        mutableStateOf(NotificationPermissions.hasNotificationAccess(context))
    }
    var hasPostNotifications by remember {
        mutableStateOf(NotificationPermissions.hasPostNotificationPermission(context))
    }
    var postNotificationsBlocked by rememberSaveable { mutableStateOf(false) }
    var ignoresBatteryOptimizations by remember {
        mutableStateOf(BatteryOptimizations.isIgnoringOptimizations(context))
    }

    val postNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPostNotifications = granted
        postNotificationsBlocked = !granted
    }

    // The notification-access toggle lives in system settings, so re-check on every resume.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationAccess = NotificationPermissions.hasNotificationAccess(context)
                hasPostNotifications = NotificationPermissions.hasPostNotificationPermission(context)
                ignoresBatteryOptimizations = BatteryOptimizations.isIgnoringOptimizations(context)
                viewModel.refresh()
                viewModel.refreshVoiceList()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val issues: List<DiagnosticIssue> = remember(
        hasNotificationAccess,
        ignoresBatteryOptimizations,
        state.enabledCount,
        voiceState,
        diagnostics,
    ) {
        DiagnosticsChecker.check(
            DiagnosticsInput(
                hasNotificationAccess = hasNotificationAccess,
                listenerConnected = diagnostics.listenerConnected,
                enabledAppCount = state.enabledCount,
                ttsReady = voiceState.isReady,
                ttsError = diagnostics.ttsError,
                hasVoices = voiceState.voices.isNotEmpty(),
                hasIndonesianVoice = voiceState.hasIndonesianVoice,
                receivedCount = diagnostics.receivedCount,
                spokenCount = diagnostics.spokenCount,
                lastSkipReason = diagnostics.lastSkipReason,
                batteryOptimizationIgnored = ignoresBatteryOptimizations,
            ),
        )
    }

    MainScreen(
        state = state,
        voiceState = voiceState,
        hasNotificationAccess = hasNotificationAccess,
        showPostNotificationBanner = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPostNotifications,
        postNotificationsBlocked = postNotificationsBlocked,
        diagnostics = diagnostics,
        diagnosticIssues = issues,
        onOpenNotificationAccessSettings = {
            NotificationPermissions.openNotificationAccessSettings(context)
        },
        onRequestPostNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onOpenAppSettings = {
            NotificationPermissions.openAppNotificationSettings(context)
        },
        onRunDiagnosticsTest = viewModel::onRunDiagnosticsTest,
        onDiagnosticAction = { action ->
            when (action) {
                DiagnosticAction.OPEN_NOTIFICATION_ACCESS ->
                    NotificationPermissions.openNotificationAccessSettings(context)

                DiagnosticAction.OPEN_TTS_SETTINGS -> TtsSettings.open(context)

                DiagnosticAction.OPEN_APP_SETTINGS ->
                    NotificationPermissions.openAppNotificationSettings(context)

                DiagnosticAction.OPEN_BATTERY_SETTINGS -> BatteryOptimizations.openSettings(context)

                DiagnosticAction.NONE -> Unit
            }
        },
        onClearDiagnostics = viewModel::onClearDiagnostics,
        onQueryChange = viewModel::onQueryChange,
        onOnlyEnabledChange = viewModel::onOnlyEnabledChange,
        onToggleApp = viewModel::onToggleApp,
        onRefresh = viewModel::refresh,
        onTestSpeech = onTestSpeech,
        onSelectVoice = viewModel::onSelectVoice,
        onSpeechRateChange = viewModel::onSpeechRateChange,
        onSpeechPitchChange = viewModel::onSpeechPitchChange,
        onPreviewSpeech = viewModel::onPreviewSpeech,
        onOpenTtsSettings = { TtsSettings.open(context) },
    )
}
