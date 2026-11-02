package com.example.notifvoice.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.notifvoice.R
import com.example.notifvoice.diagnostics.DiagnosticEvent
import com.example.notifvoice.diagnostics.DiagnosticLevel
import com.example.notifvoice.diagnostics.DiagnosticsReport
import com.example.notifvoice.diagnostics.DiagnosticsSnapshot

/**
 * Activity log for the whole pipeline: what arrived, what was spoken, what was skipped and
 * why, plus any speech-engine error. The newest event is shown first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    snapshot: DiagnosticsSnapshot,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val events = remember(snapshot.events) { snapshot.events.asReversed() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.diagnostics_sheet_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_empty_log),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(items = events, key = { it.timestampMillis.toString() + it.message }) { event ->
                        EventRow(event)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText(
                                "Alih Suara diagnostik",
                                DiagnosticsReport.build(context, snapshot),
                            ),
                        )
                        copied = true
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (copied) R.string.diagnostics_copied else R.string.diagnostics_copy,
                        ),
                    )
                }
                TextButton(
                    onClick = {
                        onClear()
                        copied = false
                    },
                ) {
                    Text(text = stringResource(R.string.diagnostics_clear))
                }
            }

            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(R.string.voice_done))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EventRow(event: DiagnosticEvent) {
    val containerColor = when (event.level) {
        DiagnosticLevel.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
        DiagnosticLevel.WARNING -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        DiagnosticLevel.INFO -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = "${event.timeLabel()} · ${event.code.name}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = event.message,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
