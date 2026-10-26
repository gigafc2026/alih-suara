package com.example.notifvoice.speech

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceSelectorTest {

    private fun voice(
        name: String,
        tag: String,
        quality: Int,
        requiresNetwork: Boolean = false,
        isInstalled: Boolean = true,
    ) = TtsVoiceOption(
        name = name,
        locale = Locale.forLanguageTag(tag),
        quality = quality,
        requiresNetwork = requiresNetwork,
        isInstalled = isInstalled,
    )

    @Test
    fun `prefers local Indonesian voice over a higher quality network voice`() {
        val local = voice("id-id-local", "id-ID", quality = 300)
        val network = voice("id-id-network", "id-ID", quality = 500, requiresNetwork = true)

        assertEquals(local, VoiceSelector.pickBestIndonesian(listOf(network, local)))
    }

    @Test
    fun `prefers installed voice over a better quality but missing voice`() {
        val installed = voice("id-installed", "id-ID", quality = 300)
        val missing = voice("id-missing", "id-ID", quality = 400, isInstalled = false)

        assertEquals(installed, VoiceSelector.pickBestIndonesian(listOf(missing, installed)))
    }

    @Test
    fun `prefers the id-ID variant when quality is equal`() {
        val indonesia = voice("id-id", "id-ID", quality = 300)
        val otherRegion = voice("id-sg", "id-SG", quality = 300)

        assertEquals(
            indonesia,
            VoiceSelector.pickBestIndonesian(listOf(otherRegion, indonesia)),
        )
    }

    @Test
    fun `ignores non-Indonesian voices`() {
        val english = voice("en-us", "en-US", quality = 500)
        val malay = voice("ms-my", "ms-MY", quality = 500)

        assertNull(VoiceSelector.pickBestIndonesian(listOf(english, malay)))
        assertNull(VoiceSelector.pickBestIndonesian(emptyList()))
    }
}
