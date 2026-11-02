package com.example.notifvoice.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.notifvoice.R
import com.example.notifvoice.diagnostics.DiagnosticAction
import com.example.notifvoice.diagnostics.DiagnosticIssue
import com.example.notifvoice.diagnostics.DiagnosticIssueId
import com.example.notifvoice.diagnostics.DiagnosticSeverity
import com.example.notifvoice.diagnostics.DiagnosticsSnapshot

/**
 * "Deteksi masalah" card.
 *
 * Shows the three things a silent notification depends on (notification access, listener
 * connection, speech engine) plus every problem the checker found, each with a button that
 * opens the right settings screen.
 */
@Composable
fun DiagnosticsCard(
    hasNotificationAccess: Boolean,
    snapshot: DiagnosticsSnapshot,
    issues: List<DiagnosticIssue>,
    onAction: (DiagnosticAction) -> Unit,
    onRunTest: () -> Unit,
    onOpenLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasError = issues.any { it.severity == DiagnosticSeverity.ERROR }
    val containerColor = when {
        hasError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        issues.isNotEmpty() -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    }
    val contentColor = when {
        hasError -> MaterialTheme.colorScheme.onErrorContainer
        issues.isNotEmpty() -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = contentColor.copy(alpha = 0.12f),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = if (issues.isEmpty()) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = contentColor,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.diagnostics_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                    )
                    Text(
                        text = stringResource(
                            when {
                                hasError -> R.string.diagnostics_status_error
                                issues.isNotEmpty() -> R.string.diagnostics_status_warning
                                else -> R.string.diagnostics_status_ok
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            StatusLine(
                ok = hasNotificationAccess,
                text = stringResource(
                    if (hasNotificationAccess) {
                        R.string.diagnostics_access_on
                    } else {
                        R.string.diagnostics_access_off
                    },
                ),
                contentColor = contentColor,
            )
            StatusLine(
                ok = snapshot.listenerConnected,
                text = stringResource(
                    if (snapshot.listenerConnected) {
                        R.string.diagnostics_listener_on
                    } else {
                        R.string.diagnostics_listener_off
                    },
                ),
                contentColor = contentColor,
            )
            StatusLine(
                ok = snapshot.ttsReady,
                text = stringResource(
                    if (snapshot.ttsReady) {
                        R.string.diagnostics_tts_on
                    } else {
                        R.string.diagnostics_tts_off
                    },
                ),
                contentColor = contentColor,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(
                    R.string.diagnostics_counters,
                    snapshot.receivedCount,
                    snapshot.spokenCount,
                    snapshot.skippedCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.75f),
            )

            if (issues.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                issues.forEach { issue ->
                    IssueRow(issue = issue, contentColor = contentColor, onAction = onAction)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onRunTest) {
                    Text(text = stringResource(R.string.diagnostics_run_test))
                }
                TextButton(onClick = onOpenLog) {
                    Text(text = stringResource(R.string.diagnostics_open_log))
                }
            }
        }
    }
}

@Composable
private fun StatusLine(
    ok: Boolean,
    text: String,
    contentColor: Color,
) {
    val dotColor = if (ok) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }

    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.9f),
        )
    }
}

@Composable
private fun IssueRow(
    issue: DiagnosticIssue,
    contentColor: Color,
    onAction: (DiagnosticAction) -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = stringResource(issueTitleRes(issue.id)),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
        Text(
            text = issueDetail(issue),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.8f),
        )
        val actionLabel = actionLabelRes(issue.action)
        if (actionLabel != null) {
            TextButton(
                onClick = { onAction(issue.action) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 0.dp,
                    vertical = 4.dp,
                ),
            ) {
                Text(text = stringResource(actionLabel))
            }
        }
    }
}

private fun issueTitleRes(id: DiagnosticIssueId): Int = when (id) {
    DiagnosticIssueId.NO_NOTIFICATION_ACCESS -> R.string.issue_no_access_title
    DiagnosticIssueId.LISTENER_NOT_CONNECTED -> R.string.issue_listener_title
    DiagnosticIssueId.NO_ENABLED_APPS -> R.string.issue_no_apps_title
    DiagnosticIssueId.TTS_INIT_FAILED -> R.string.issue_tts_failed_title
    DiagnosticIssueId.TTS_NOT_READY -> R.string.issue_tts_not_ready_title
    DiagnosticIssueId.NO_VOICE_AVAILABLE -> R.string.issue_no_voice_title
    DiagnosticIssueId.NO_INDONESIAN_VOICE -> R.string.issue_no_indonesian_voice_title
    DiagnosticIssueId.NOTHING_SPOKEN_YET -> R.string.issue_nothing_spoken_title
    DiagnosticIssueId.BATTERY_RESTRICTED -> R.string.issue_battery_title
}

@Composable
private fun issueDetail(issue: DiagnosticIssue): String = when (issue.id) {
    DiagnosticIssueId.NO_NOTIFICATION_ACCESS -> stringResource(R.string.issue_no_access_detail)
    DiagnosticIssueId.LISTENER_NOT_CONNECTED -> stringResource(R.string.issue_listener_detail)
    DiagnosticIssueId.NO_ENABLED_APPS -> stringResource(R.string.issue_no_apps_detail)
    DiagnosticIssueId.TTS_INIT_FAILED -> stringResource(
        R.string.issue_tts_failed_detail,
        issue.arguments.firstOrNull().orEmpty(),
    )

    DiagnosticIssueId.TTS_NOT_READY -> stringResource(R.string.issue_tts_not_ready_detail)
    DiagnosticIssueId.NO_VOICE_AVAILABLE -> stringResource(R.string.issue_no_voice_detail)
    DiagnosticIssueId.NO_INDONESIAN_VOICE -> stringResource(R.string.issue_no_indonesian_voice_detail)
    DiagnosticIssueId.NOTHING_SPOKEN_YET -> stringResource(R.string.issue_nothing_spoken_detail)
    DiagnosticIssueId.BATTERY_RESTRICTED -> stringResource(R.string.issue_battery_detail)
}

private fun actionLabelRes(action: DiagnosticAction): Int? = when (action) {
    DiagnosticAction.NONE -> null
    DiagnosticAction.OPEN_NOTIFICATION_ACCESS -> R.string.access_action
    DiagnosticAction.OPEN_TTS_SETTINGS -> R.string.voice_open_settings
    DiagnosticAction.OPEN_APP_SETTINGS -> R.string.open_app_settings
    DiagnosticAction.OPEN_BATTERY_SETTINGS -> R.string.issue_battery_action
}
