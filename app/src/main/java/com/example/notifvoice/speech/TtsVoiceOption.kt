package com.example.notifvoice.speech

import java.util.Locale

/**
 * Platform-independent description of one voice exposed by the TTS engine.
 * Keeping this free of Android classes makes the selection logic unit-testable.
 */
data class TtsVoiceOption(
    val name: String,
    val locale: Locale,
    val quality: Int,
    val requiresNetwork: Boolean,
    val isInstalled: Boolean,
) {
    val isIndonesian: Boolean
        get() = locale.language.equals("id", ignoreCase = true)

    val languageLabel: String
        get() = locale.displayLanguage.replaceFirstChar { it.uppercase() }
}

/** Picks the most suitable Indonesian voice without user interaction. */
object VoiceSelector {

    fun pickBestIndonesian(options: List<TtsVoiceOption>): TtsVoiceOption? =
        options.asSequence()
            .filter { it.isIndonesian }
            .maxByOrNull(::score)

    /**
     * Prefers on-device voices (notifications are read offline), then installed voices,
     * then quality, with a small bonus for the `id-ID` country variant.
     */
    private fun score(option: TtsVoiceOption): Int {
        var score = option.quality
        if (!option.requiresNetwork) score += 1_000
        if (option.isInstalled) score += 200
        if (option.locale.country.equals("ID", ignoreCase = true)) score += 20
        if (option.locale.country.isNotEmpty()) score += 5
        return score
    }
}

/** Snapshot of the TTS engine that the UI can render. */
data class SpeechState(
    val isReady: Boolean = false,
    val voices: List<TtsVoiceOption> = emptyList(),
    val appliedVoice: TtsVoiceOption? = null,
    val savedVoiceName: String? = null,
    val hasIndonesianVoice: Boolean = false,
    val speechRate: Float = SpeechTuning.DEFAULT_RATE,
    val speechPitch: Float = SpeechTuning.DEFAULT_PITCH,
)
