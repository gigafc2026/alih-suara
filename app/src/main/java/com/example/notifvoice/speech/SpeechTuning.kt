package com.example.notifvoice.speech

import java.util.Locale

/**
 * Bounds, defaults and display formatting for the user-adjustable TTS rate and pitch.
 *
 * Kept free of Android classes so the clamping/formatting rules can be unit-tested.
 * Android's [android.speech.tts.TextToSpeech] accepts the same 0.5–2.0 range.
 */
object SpeechTuning {

    const val MIN_RATE = 0.5f
    const val MAX_RATE = 2.0f
    const val DEFAULT_RATE = 1.0f

    const val MIN_PITCH = 0.5f
    const val MAX_PITCH = 2.0f
    const val DEFAULT_PITCH = 1.0f

    fun clampRate(value: Float): Float =
        if (value.isNaN()) DEFAULT_RATE else value.coerceIn(MIN_RATE, MAX_RATE)

    fun clampPitch(value: Float): Float =
        if (value.isNaN()) DEFAULT_PITCH else value.coerceIn(MIN_PITCH, MAX_PITCH)

    /** Formats a multiplier for the Indonesian UI, e.g. `1.0` becomes `1,0×`. */
    fun formatMultiplier(value: Float): String =
        String.format(Locale.forLanguageTag("id-ID"), "%.1f×", value)
}
