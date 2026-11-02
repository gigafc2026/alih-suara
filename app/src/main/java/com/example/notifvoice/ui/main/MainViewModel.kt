package com.example.notifvoice.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.notifvoice.data.model.InstalledApp
import com.example.notifvoice.data.repository.AppFilterRepository
import com.example.notifvoice.data.repository.InstalledAppsRepository
import com.example.notifvoice.diagnostics.DiagnosticCode
import com.example.notifvoice.diagnostics.DiagnosticsSnapshot
import com.example.notifvoice.diagnostics.DiagnosticsStore
import com.example.notifvoice.speech.SpeechAnnouncer
import com.example.notifvoice.speech.SpeechState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * MVVM state holder for the application list.
 *
 * It merges three sources: the installed apps (PackageManager), the enabled package
 * set (Room, via [AppFilterRepository]) and the UI filters (search query + "active only").
 * It also exposes the diagnostics log so the home screen can explain a silent notification.
 */
class MainViewModel(
    private val installedAppsRepository: InstalledAppsRepository,
    private val appFilterRepository: AppFilterRepository,
    private val speechAnnouncer: SpeechAnnouncer,
    private val diagnostics: DiagnosticsStore,
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val query = MutableStateFlow("")
    private val onlyEnabled = MutableStateFlow(false)
    private val isLoading = MutableStateFlow(true)

    private val enabledPackages: StateFlow<Set<String>> = appFilterRepository.enabledPackages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    private var refreshJob: Job? = null

    /** Engine readiness, available voices and the currently applied voice. */
    val voiceState: StateFlow<SpeechState> = speechAnnouncer.state

    /** Detected problems and the recent pipeline log. */
    val diagnosticsState: StateFlow<DiagnosticsSnapshot> = diagnostics.state

    val uiState: StateFlow<MainUiState> = combine(
        installedApps,
        enabledPackages,
        query,
        onlyEnabled,
        isLoading,
    ) { apps, enabled, searchQuery, filterEnabledOnly, loading ->
        val visibleApps = apps
            .asSequence()
            .filter { app -> !filterEnabledOnly || app.packageName in enabled }
            .filter { app ->
                searchQuery.isBlank() ||
                    app.label.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)
            }
            .map { app ->
                AppListItem(
                    packageName = app.packageName,
                    label = app.label,
                    isEnabled = app.packageName in enabled,
                )
            }
            .toList()

        MainUiState(
            isLoading = loading,
            query = searchQuery,
            onlyEnabled = filterEnabledOnly,
            apps = visibleApps,
            enabledCount = enabled.size,
            totalCount = apps.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MainUiState(),
    )

    init {
        refresh()
    }

    /** Re-reads installed apps (call on resume so new installs/uninstalls show up). */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            if (installedApps.value.isEmpty()) isLoading.value = true
            val apps = installedAppsRepository.loadInstalledApps()
            installedApps.value = apps
            appFilterRepository.pruneUninstalled(apps.map { it.packageName })
            isLoading.value = false
        }
    }

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onOnlyEnabledChange(value: Boolean) {
        onlyEnabled.value = value
    }

    /** Applies a voice (null = automatic Indonesian) and speaks a short sample. */
    fun onSelectVoice(voiceName: String?) {
        speechAnnouncer.selectVoice(voiceName, speakSample = true)
    }

    /** Applies a new speech rate (0.5×–2.0×) and demonstrates it. */
    fun onSpeechRateChange(rate: Float) {
        speechAnnouncer.setSpeechRate(rate, speakSample = true)
    }

    /** Applies a new speech pitch (0.5×–2.0×) and demonstrates it. */
    fun onSpeechPitchChange(pitch: Float) {
        speechAnnouncer.setSpeechPitch(pitch, speakSample = true)
    }

    /** Repeats the sample sentence with the current voice, rate and pitch. */
    fun onPreviewSpeech() {
        speechAnnouncer.speakSample()
    }

    /** Picks up newly installed TTS voices when the app returns to the foreground. */
    fun refreshVoiceList() {
        speechAnnouncer.refreshVoices()
    }

    /**
     * Runs the "does the whole chain still work?" test from the diagnostics card: the speech
     * engine is asked to say something, and the result is written to the log.
     */
    fun onRunDiagnosticsTest() {
        val ready = speechAnnouncer.state.value.isReady
        val accepted = speechAnnouncer.speakSample()

        if (accepted && ready) {
            diagnostics.info(
                DiagnosticCode.CHECK_PASSED,
                "Uji suara dijalankan, mesin suara siap",
            )
        } else {
            diagnostics.error(
                DiagnosticCode.CHECK_FAILED,
                "Uji suara gagal: mesin suara belum siap",
            )
        }
    }

    fun onClearDiagnostics() {
        diagnostics.clearHistory()
    }

    fun onToggleApp(packageName: String, enabled: Boolean) {
        val label = installedApps.value.firstOrNull { it.packageName == packageName }?.label
            ?: packageName
        viewModelScope.launch {
            appFilterRepository.setEnabled(
                packageName = packageName,
                appLabel = label,
                enabled = enabled,
            )
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(
            installedAppsRepository: InstalledAppsRepository,
            appFilterRepository: AppFilterRepository,
            speechAnnouncer: SpeechAnnouncer,
            diagnostics: DiagnosticsStore,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MainViewModel(
                    installedAppsRepository = installedAppsRepository,
                    appFilterRepository = appFilterRepository,
                    speechAnnouncer = speechAnnouncer,
                    diagnostics = diagnostics,
                )
            }
        }
    }
}
