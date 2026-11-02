package com.example.notifvoice.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.notifvoice.R
import com.example.notifvoice.diagnostics.DiagnosticAction
import com.example.notifvoice.diagnostics.DiagnosticIssue
import com.example.notifvoice.diagnostics.DiagnosticsSnapshot
import com.example.notifvoice.speech.SpeechState
import com.example.notifvoice.speech.TtsVoiceOption
import com.example.notifvoice.ui.components.AppRow
import com.example.notifvoice.ui.components.DiagnosticsCard
import com.example.notifvoice.ui.components.DiagnosticsSheet
import com.example.notifvoice.ui.components.NotificationAccessCard
import com.example.notifvoice.ui.components.PostNotificationCard
import com.example.notifvoice.ui.components.VoiceCard
import com.example.notifvoice.ui.components.VoicePickerSheet
import com.example.notifvoice.ui.theme.NotifVoiceTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MainUiState,
    voiceState: SpeechState,
    hasNotificationAccess: Boolean,
    showPostNotificationBanner: Boolean,
    postNotificationsBlocked: Boolean,
    diagnostics: DiagnosticsSnapshot,
    diagnosticIssues: List<DiagnosticIssue>,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRunDiagnosticsTest: () -> Unit,
    onDiagnosticAction: (DiagnosticAction) -> Unit,
    onClearDiagnostics: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOnlyEnabledChange: (Boolean) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onTestSpeech: () -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onPreviewSpeech: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showVoicePicker by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsLog by rememberSaveable { mutableStateOf(false) }

    if (showVoicePicker) {
        VoicePickerSheet(
            voiceState = voiceState,
            onDismiss = { showVoicePicker = false },
            onSelectVoice = onSelectVoice,
            onSpeechRateChange = onSpeechRateChange,
            onSpeechPitchChange = onSpeechPitchChange,
            onPreviewSpeech = onPreviewSpeech,
            onOpenTtsSettings = onOpenTtsSettings,
        )
    }

    if (showDiagnosticsLog) {
        DiagnosticsSheet(
            snapshot = diagnostics,
            onDismiss = { showDiagnosticsLog = false },
            onClear = onClearDiagnostics,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.alih_suara_logo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.header_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = if (state.enabledCount == 0) {
                                    stringResource(R.string.header_subtitle_empty)
                                } else {
                                    pluralStringResource(
                                        R.plurals.header_subtitle,
                                        state.enabledCount,
                                        state.enabledCount,
                                        state.totalCount,
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.refresh),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "notification_access") {
                NotificationAccessCard(
                    hasAccess = hasNotificationAccess,
                    onOpenSettings = onOpenNotificationAccessSettings,
                )
            }

            item(key = "diagnostics") {
                DiagnosticsCard(
                    hasNotificationAccess = hasNotificationAccess,
                    snapshot = diagnostics,
                    issues = diagnosticIssues,
                    onAction = onDiagnosticAction,
                    onRunTest = onRunDiagnosticsTest,
                    onOpenLog = { showDiagnosticsLog = true },
                )
            }

            if (showPostNotificationBanner) {
                item(key = "post_notifications") {
                    PostNotificationCard(
                        blocked = postNotificationsBlocked,
                        onAllow = onRequestPostNotifications,
                        onOpenSettings = onOpenAppSettings,
                    )
                }
            }

            item(key = "voice") {
                VoiceCard(
                    voiceState = voiceState,
                    onChooseVoice = { showVoicePicker = true },
                )
            }

            item(key = "search_and_filter") {
                SearchAndFilter(
                    query = state.query,
                    onlyEnabled = state.onlyEnabled,
                    enabledCount = state.enabledCount,
                    onQueryChange = onQueryChange,
                    onOnlyEnabledChange = onOnlyEnabledChange,
                    onTestSpeech = onTestSpeech,
                )
            }

            item(key = "section_header") {
                SectionHeader(count = state.apps.size)
            }

            when {
                state.isLoading -> item(key = "loading") { LoadingRow() }
                state.apps.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        onlyEnabled = state.onlyEnabled,
                        hasQuery = state.query.isNotBlank(),
                    )
                }

                else -> items(
                    items = state.apps,
                    key = { it.packageName },
                ) { app ->
                    AppRow(
                        app = app,
                        onToggle = { enabled -> onToggleApp(app.packageName, enabled) },
                    )
                }
            }

            item(key = "footer") { FooterNote() }
        }
    }
}

@Composable
private fun SearchAndFilter(
    query: String,
    onlyEnabled: Boolean,
    enabledCount: Int,
    onQueryChange: (String) -> Unit,
    onOnlyEnabledChange: (Boolean) -> Unit,
    onTestSpeech: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Search, contentDescription = null)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.clear_search),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilterChip(
                selected = !onlyEnabled,
                onClick = { onOnlyEnabledChange(false) },
                label = { Text(stringResource(R.string.filter_all)) },
            )
            FilterChip(
                selected = onlyEnabled,
                onClick = { onOnlyEnabledChange(true) },
                label = {
                    Text(
                        text = if (enabledCount > 0) {
                            stringResource(R.string.filter_enabled_count, enabledCount)
                        } else {
                            stringResource(R.string.filter_enabled)
                        },
                    )
                },
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onTestSpeech) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.test_speech))
            }
        }
    }
}

@Composable
private fun SectionHeader(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.section_apps),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = pluralStringResource(R.plurals.section_apps_count, count, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.loading_apps),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyState(onlyEnabled: Boolean, hasQuery: Boolean) {
    val title = when {
        hasQuery -> R.string.empty_search_title
        onlyEnabled -> R.string.empty_enabled_title
        else -> R.string.empty_search_title
    }
    val description = when {
        hasQuery -> R.string.empty_search_description
        onlyEnabled -> R.string.empty_enabled_description
        else -> R.string.empty_search_description
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun FooterNote() {
    Text(
        text = stringResource(R.string.footer_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
    NotifVoiceTheme(dynamicColor = false) {
        MainScreen(
            state = MainUiState(
                isLoading = false,
                apps = listOf(
                    AppListItem("com.whatsapp", "WhatsApp", isEnabled = true),
                    AppListItem("com.instagram.android", "Instagram", isEnabled = false),
                    AppListItem("com.spotify.music", "Spotify", isEnabled = false),
                ),
                enabledCount = 1,
                totalCount = 3,
            ),
            voiceState = SpeechState(
                isReady = true,
                voices = listOf(
                    TtsVoiceOption(
                        name = "id-id-x-idc-local",
                        locale = java.util.Locale.forLanguageTag("id-ID"),
                        quality = 400,
                        requiresNetwork = false,
                        isInstalled = true,
                    ),
                ),
                appliedVoice = TtsVoiceOption(
                    name = "id-id-x-idc-local",
                    locale = java.util.Locale.forLanguageTag("id-ID"),
                    quality = 400,
                    requiresNetwork = false,
                    isInstalled = true,
                ),
                hasIndonesianVoice = true,
            ),
            hasNotificationAccess = false,
            showPostNotificationBanner = true,
            postNotificationsBlocked = false,
            diagnostics = DiagnosticsSnapshot(),
            diagnosticIssues = emptyList(),
            onOpenNotificationAccessSettings = {},
            onRequestPostNotifications = {},
            onOpenAppSettings = {},
            onRunDiagnosticsTest = {},
            onDiagnosticAction = {},
            onClearDiagnostics = {},
            onQueryChange = {},
            onOnlyEnabledChange = {},
            onToggleApp = { _, _ -> },
            onRefresh = {},
            onTestSpeech = {},
            onSelectVoice = {},
            onSpeechRateChange = {},
            onSpeechPitchChange = {},
            onPreviewSpeech = {},
            onOpenTtsSettings = {},
        )
    }
}
