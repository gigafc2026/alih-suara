package com.example.notifvoice.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.notifvoice.speech.SpeechTuning
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.voiceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_preferences",
    // A half-written file must not kill the app on the next launch: fall back to defaults
    // instead of throwing CorruptionException while the TTS engine starts up.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Stores the TTS voice the user picked, by `Voice.name` (engine-specific identifier),
 * plus the speech rate and pitch used for every utterance.
 *
 * Missing values mean "automatic": the best installed Indonesian voice, and the
 * engine's normal speed/pitch (1.0).
 */
class VoicePreferences(context: Context) {

    private val dataStore = context.applicationContext.voiceDataStore

    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }

    val selectedVoiceName: Flow<String?> = preferences
        .map { values -> values[KEY_SELECTED_VOICE] }

    val speechRate: Flow<Float> = preferences
        .map { values ->
            SpeechTuning.clampRate(values[KEY_SPEECH_RATE] ?: SpeechTuning.DEFAULT_RATE)
        }

    val speechPitch: Flow<Float> = preferences
        .map { values ->
            SpeechTuning.clampPitch(values[KEY_SPEECH_PITCH] ?: SpeechTuning.DEFAULT_PITCH)
        }

    suspend fun setSelectedVoice(voiceName: String?) {
        dataStore.edit { values ->
            if (voiceName.isNullOrBlank()) {
                values.remove(KEY_SELECTED_VOICE)
            } else {
                values[KEY_SELECTED_VOICE] = voiceName
            }
        }
    }

    suspend fun setSpeechRate(rate: Float) {
        dataStore.edit { values ->
            values[KEY_SPEECH_RATE] = SpeechTuning.clampRate(rate)
        }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        dataStore.edit { values ->
            values[KEY_SPEECH_PITCH] = SpeechTuning.clampPitch(pitch)
        }
    }

    private companion object {
        val KEY_SELECTED_VOICE = stringPreferencesKey("selected_tts_voice")
        val KEY_SPEECH_RATE = floatPreferencesKey("speech_rate")
        val KEY_SPEECH_PITCH = floatPreferencesKey("speech_pitch")
    }
}
