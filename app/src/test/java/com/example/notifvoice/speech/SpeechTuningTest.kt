package com.example.notifvoice.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTuningTest {

    @Test
    fun `rate is clamped to the supported range`() {
        assertEquals(SpeechTuning.MIN_RATE, SpeechTuning.clampRate(0.1f), 0.0001f)
        assertEquals(SpeechTuning.MAX_RATE, SpeechTuning.clampRate(3.5f), 0.0001f)
        assertEquals(1.3f, SpeechTuning.clampRate(1.3f), 0.0001f)
    }

    @Test
    fun `pitch is clamped to the supported range`() {
        assertEquals(SpeechTuning.MIN_PITCH, SpeechTuning.clampPitch(0.0f), 0.0001f)
        assertEquals(SpeechTuning.MAX_PITCH, SpeechTuning.clampPitch(9.0f), 0.0001f)
        assertEquals(0.8f, SpeechTuning.clampPitch(0.8f), 0.0001f)
    }

    @Test
    fun `NaN falls back to the default instead of breaking the engine`() {
        assertEquals(SpeechTuning.DEFAULT_RATE, SpeechTuning.clampRate(Float.NaN), 0.0001f)
        assertEquals(SpeechTuning.DEFAULT_PITCH, SpeechTuning.clampPitch(Float.NaN), 0.0001f)
    }

    @Test
    fun `multiplier is formatted with an Indonesian decimal comma`() {
        assertEquals("1,0×", SpeechTuning.formatMultiplier(1.0f))
        assertEquals("0,5×", SpeechTuning.formatMultiplier(0.5f))
        assertEquals("2,0×", SpeechTuning.formatMultiplier(2.0f))
    }
}
