package com.example.notifvoice.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notifvoice.R
import com.example.notifvoice.speech.SpeechState
import com.example.notifvoice.speech.SpeechTuning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicePickerSheet(
    voiceState: SpeechState,
    onDismiss: () -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onPreviewSpeech: () -> Unit,
    onOpenTtsSettings: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAllLanguages by rememberSaveable { mutableStateOf(false) }

    val visibleVoices = if (showAllLanguages) {
        voiceState.voices
    } else {
        voiceState.voices.filter { it.isIndonesian }
    }

    val onlineLabel = stringResource(R.string.voice_label_online)
    val notInstalledLabel = stringResource(R.string.voice_label_not_installed)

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
                text = stringResource(R.string.voice_sheet_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.voice_sheet_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !showAllLanguages,
                    onClick = { showAllLanguages = false },
                    label = { Text(stringResource(R.string.voice_filter_indonesian)) },
                )
                FilterChip(
                    selected = showAllLanguages,
                    onClick = { showAllLanguages = true },
                    label = { Text(stringResource(R.string.voice_filter_all)) },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (!voiceState.isReady) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.voice_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                ) {
                    item(key = "tuning") {
                        SpeechTuningSection(
                            rate = voiceState.speechRate,
                            pitch = voiceState.speechPitch,
                            onRateChange = onSpeechRateChange,
                            onPitchChange = onSpeechPitchChange,
                            onPreview = onPreviewSpeech,
                        )
                    }

                    item(key = "automatic") {
                        VoiceRow(
                            title = stringResource(R.string.voice_auto_title),
                            subtitle = stringResource(R.string.voice_auto_subtitle),
                            selected = voiceState.savedVoiceName == null,
                            onClick = { onSelectVoice(null) },
                        )
                    }

                    items(items = visibleVoices, key = { it.name }) { voice ->
                        VoiceRow(
                            title = voice.locale.displayName,
                            subtitle = voice.name,
                            badges = buildList {
                                if (voice.requiresNetwork) add(onlineLabel)
                                if (!voice.isInstalled) add(notInstalledLabel)
                            },
                            selected = voiceState.savedVoiceName == voice.name,
                            onClick = { onSelectVoice(voice.name) },
                        )
                    }

                    if (visibleVoices.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = stringResource(
                                    if (voiceState.voices.isEmpty()) {
                                        R.string.voice_no_voices
                                    } else {
                                        R.string.voice_none_indonesian
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }

                    if (!voiceState.hasIndonesianVoice) {
                        item(key = "install_hint") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.voice_install_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onOpenTtsSettings) {
                    Text(text = stringResource(R.string.voice_open_settings))
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.voice_done))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SpeechTuningSection(
    rate: Float,
    pitch: Float,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onPreview: () -> Unit,
) {
    var localRate by remember(rate) { mutableFloatStateOf(rate) }
    var localPitch by remember(pitch) { mutableFloatStateOf(pitch) }

    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.voice_tuning_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPreview) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.voice_preview))
            }
        }

        TuningSlider(
            label = stringResource(R.string.voice_rate_label),
            valueLabel = SpeechTuning.formatMultiplier(localRate),
            value = localRate,
            range = SpeechTuning.MIN_RATE..SpeechTuning.MAX_RATE,
            onValueChange = { localRate = it },
            onValueChangeFinished = { onRateChange(localRate) },
        )

        TuningSlider(
            label = stringResource(R.string.voice_pitch_label),
            valueLabel = SpeechTuning.formatMultiplier(localPitch),
            value = localPitch,
            range = SpeechTuning.MIN_PITCH..SpeechTuning.MAX_PITCH,
            onValueChange = { localPitch = it },
            onValueChangeFinished = { onPitchChange(localPitch) },
        )

        Text(
            text = stringResource(R.string.voice_tuning_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun TuningSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    badges: List<String> = emptyList(),
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    badges.forEach { badge ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
