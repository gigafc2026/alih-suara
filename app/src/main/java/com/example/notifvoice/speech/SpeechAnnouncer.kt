package com.example.notifvoice.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.notifvoice.R
import com.example.notifvoice.data.settings.VoicePreferences
import com.example.notifvoice.diagnostics.DiagnosticCode
import com.example.notifvoice.diagnostics.DiagnosticsStore
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Thin, process-wide wrapper around the platform [TextToSpeech] engine.
 *
 * Behaviour:
 *  - Prefers a Bahasa Indonesia voice by default (local, installed, high quality first),
 *    and falls back to the system language only when no Indonesian voice exists.
 *  - Lets the user pick a specific voice, speech rate and pitch; all three are persisted
 *    through [VoicePreferences] and applied again after every engine restart.
 *  - Queues short announcements and speaks them one after another (never overlaps).
 *  - Requests transient audio focus so music/podcasts duck while a notification is read.
 *  - **Retries a failed engine initialisation.** Before, a single failed start (common right
 *    after boot or while the TTS engine updates itself) left the app permanently silent until
 *    the process died, with nothing on screen to explain it.
 *  - Reports every failure to [DiagnosticsStore] so the UI can show what is wrong.
 */
class SpeechAnnouncer(
    context: Context,
    private val voicePreferences: VoicePreferences,
    private val diagnostics: DiagnosticsStore,
) {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(AudioManager::class.java)

    private val lock = Any()
    private val pendingUtterances = ArrayDeque<String>()

    private var engine: TextToSpeech? = null
    private var isReady = false
    private var isSpeaking = false
    private var hasAudioFocus = false
    private var savedVoiceName: String? = null
    private var appliedVoiceName: String? = null
    private var speechRate: Float = SpeechTuning.DEFAULT_RATE
    private var speechPitch: Float = SpeechTuning.DEFAULT_PITCH
    private var initAttempts = 0
    private var retryJob: Job? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    private val speechAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(speechAttributes)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { }
            .build()
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = handleUtteranceFinished()

        override fun onError(utteranceId: String?) {
            diagnostics.warning(
                DiagnosticCode.TTS_UTTERANCE_ERROR,
                "Pembacaan gagal tanpa kode kesalahan",
            )
            handleUtteranceFinished()
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            Log.w(TAG, "Speech failed (code=$errorCode, id=$utteranceId)")
            diagnostics.warning(
                DiagnosticCode.TTS_UTTERANCE_ERROR,
                "Pembacaan gagal (kode=$errorCode)",
            )
            handleUtteranceFinished()
        }
    }

    init {
        initEngine()

        scope.launch {
            voicePreferences.selectedVoiceName.collect { name ->
                handleSavedVoiceChanged(name)
            }
        }

        scope.launch {
            voicePreferences.speechRate.collect { rate ->
                applyRate(rate, persist = false, speakSample = false)
            }
        }

        scope.launch {
            voicePreferences.speechPitch.collect { pitch ->
                applyPitch(pitch, persist = false, speakSample = false)
            }
        }
    }

    /**
     * Speaks a notification in the format: "Notifikasi dari <judul>, isinya: <isi pesan>".
     *
     * @return false when the announcement could not be handed to the engine at all, so the
     *   caller does not mark the notification as read.
     */
    fun announce(title: String?, message: String?, appLabel: String? = null): Boolean {
        val body = message?.normalizeForSpeech()?.takeIf { it.isNotEmpty() } ?: return false
        val speaker = title?.normalizeForSpeech()?.takeIf { it.isNotEmpty() }
            ?: appLabel?.normalizeForSpeech()?.takeIf { it.isNotEmpty() }
            ?: appContext.getString(R.string.app_name)

        return speak(appContext.getString(R.string.speech_template, speaker, body))
    }

    /** Selects a voice by engine name, or `null` for the automatic Indonesian default. */
    fun selectVoice(voiceName: String?, speakSample: Boolean = false) {
        scope.launch {
            voicePreferences.setSelectedVoice(voiceName)
            savedVoiceName = voiceName

            val tts = engine
            if (tts != null && isEngineReady()) {
                applySelection(tts, voiceName)
                publishState(tts)
                if (speakSample) {
                    speak(appContext.getString(R.string.voice_sample))
                }
            }
        }
    }

    /**
     * Changes how fast notifications are read (0.5×–2.0×). The value is applied to the
     * running engine right away, persisted, and optionally demonstrated with a sample.
     */
    fun setSpeechRate(rate: Float, speakSample: Boolean = false) {
        applyRate(SpeechTuning.clampRate(rate), persist = true, speakSample = speakSample)
    }

    /** Changes the voice pitch (0.5×–2.0×). Persisted and applied immediately. */
    fun setSpeechPitch(pitch: Float, speakSample: Boolean = false) {
        applyPitch(SpeechTuning.clampPitch(pitch), persist = true, speakSample = speakSample)
    }

    /** Repeats the sample sentence so the current voice, rate and pitch can be compared. */
    fun speakSample(): Boolean = speak(appContext.getString(R.string.voice_sample))

    /**
     * Queues [text] for speaking.
     *
     * @return true when the utterance was accepted (spoken now or queued until the engine is
     *   ready), false when there is no usable engine.
     */
    fun speak(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.isEmpty()) return false

        val hasEngine = synchronized(lock) { engine != null }
        if (!hasEngine) {
            diagnostics.warning(
                DiagnosticCode.TTS_NOT_READY,
                "Mesin suara belum siap, pengumuman tidak bisa dibacakan",
            )
            return false
        }

        val queuedUntilReady = synchronized(lock) {
            while (pendingUtterances.size >= MAX_QUEUED_UTTERANCES) {
                pendingUtterances.removeFirst()
            }
            pendingUtterances.addLast(normalized)
            !isReady
        }

        if (queuedUntilReady) {
            diagnostics.warning(
                DiagnosticCode.TTS_NOT_READY,
                "Mesin suara masih disiapkan, pengumuman ditunda",
            )
            return true
        }

        speakNextIfIdle()
        return true
    }

    fun stop() {
        synchronized(lock) {
            pendingUtterances.clear()
            isSpeaking = false
        }
        engine?.stop()
        abandonAudioFocus()
    }

    fun shutdown() {
        synchronized(lock) {
            pendingUtterances.clear()
            isReady = false
            isSpeaking = false
        }
        scope.cancel()
        engine?.stop()
        engine?.shutdown()
        engine = null
        abandonAudioFocus()
    }

    /**
     * Re-reads the engine's voice list and re-applies the selection. Call this when the
     * user returns from the system TTS settings after installing new voice data.
     */
    fun refreshVoices() {
        scope.launch {
            val tts = engine ?: return@launch
            if (!isEngineReady()) return@launch

            val voices = tts.voices.orEmpty()
            val appliedStillExists = appliedVoiceName != null &&
                voices.any { it.name == appliedVoiceName }
            val automaticChoice = if (savedVoiceName == null) {
                VoiceSelector.pickBestIndonesian(voices.map { it.toOption() })?.name
            } else {
                null
            }

            val shouldReapply = !appliedStillExists ||
                (automaticChoice != null && automaticChoice != appliedVoiceName)
            if (shouldReapply) {
                applySelection(tts, savedVoiceName)
            }
            publishState(tts)
        }
    }

    private fun initEngine() {
        synchronized(lock) {
            if (engine != null) return
        }

        initAttempts++
        val tts = TextToSpeech(appContext) { status -> handleEngineInitialized(status) }
        tts.setOnUtteranceProgressListener(progressListener)

        synchronized(lock) {
            engine = tts
            isReady = false
        }
    }

    private fun handleEngineInitialized(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e(TAG, "Text-to-Speech initialization failed (status=$status)")
            releaseEngine()
            diagnostics.ttsFailed("Mesin suara gagal disiapkan (kode=$status)")
            scheduleEngineRetry()
            return
        }

        val tts = synchronized(lock) { engine }
        if (tts == null) {
            // The callback arrived before the engine reference was stored; try again shortly.
            scheduleEngineRetry()
            return
        }

        configureBase(tts)
        applySelection(tts, savedVoiceName)

        initAttempts = 0
        synchronized(lock) { isReady = true }
        publishState(tts)
        diagnostics.ttsReady(
            "Mesin suara siap (${_state.value.appliedVoice?.name ?: "suara otomatis"})",
        )
        speakNextIfIdle()
    }

    private fun releaseEngine() {
        val tts = synchronized(lock) {
            val current = engine
            engine = null
            isReady = false
            current
        }
        runCatching { tts?.shutdown() }
    }

    /**
     * A notification must not vanish because the engine was momentarily unavailable: retry
     * with a growing delay and only give up after [MAX_INIT_ATTEMPTS].
     */
    private fun scheduleEngineRetry() {
        if (initAttempts > MAX_INIT_ATTEMPTS) {
            synchronized(lock) { pendingUtterances.clear() }
            diagnostics.error(
                DiagnosticCode.TTS_INIT_FAILED,
                "Mesin suara tidak bisa disiapkan. Buka Pengaturan TTS untuk memeriksa mesin suara.",
            )
            return
        }

        val delayMillis = INIT_RETRY_DELAY_MS * initAttempts
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(delayMillis)
            diagnostics.warning(
                DiagnosticCode.TTS_RETRY,
                "Mencoba menyiapkan mesin suara lagi (percobaan ${initAttempts + 1})",
            )
            initEngine()
        }
    }

    private fun handleSavedVoiceChanged(name: String?) {
        val changed = savedVoiceName != name
        savedVoiceName = name
        if (!changed || !isEngineReady()) return

        val tts = engine ?: return
        applySelection(tts, name)
        publishState(tts)
    }

    /** Applies [voiceName] when it exists, otherwise falls back to the Indonesian default. */
    private fun applySelection(tts: TextToSpeech, voiceName: String?) {
        val voices = tts.voices.orEmpty()
        val requested = voiceName?.let { name -> voices.firstOrNull { it.name == name } }

        if (requested != null) {
            val result = runCatching { tts.setVoice(requested) }
                .getOrDefault(TextToSpeech.ERROR)
            if (result == TextToSpeech.SUCCESS) {
                appliedVoiceName = requested.name
                applyTuning(tts)
                Log.i(TAG, "TTS voice set to ${requested.name}")
                return
            }
            Log.w(TAG, "Could not apply voice ${requested.name} (result=$result)")
        }

        applyAutomaticVoice(tts)
        applyTuning(tts)
    }

    /** Picks the best Indonesian voice, then falls back to language selection. */
    private fun applyAutomaticVoice(tts: TextToSpeech) {
        val options = tts.voices.orEmpty().map { it.toOption() }
        val best = VoiceSelector.pickBestIndonesian(options)

        if (best != null) {
            val voice = tts.voices.orEmpty().firstOrNull { it.name == best.name }
            if (voice != null &&
                runCatching { tts.setVoice(voice) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS
            ) {
                appliedVoiceName = voice.name
                Log.i(TAG, "Using Indonesian voice ${voice.name}")
                return
            }
        }

        val candidates = listOf(
            Locale.forLanguageTag("id-ID"),
            Locale.getDefault(),
            Locale.US,
        )
        val chosen = candidates.firstOrNull { locale ->
            tts.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE
        }
        if (chosen != null) {
            tts.setLanguage(chosen)
            appliedVoiceName = null
            Log.i(TAG, "No Indonesian voice, using language ${chosen.toLanguageTag()}")
        }
    }

    private fun configureBase(tts: TextToSpeech) {
        tts.setAudioAttributes(speechAttributes)
        applyTuning(tts)
    }

    /** Engines may reset rate/pitch when the voice or language changes, so re-apply both. */
    private fun applyTuning(tts: TextToSpeech) {
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
    }

    private fun applyRate(value: Float, persist: Boolean, speakSample: Boolean) {
        val clamped = SpeechTuning.clampRate(value)
        val changed = speechRate != clamped
        speechRate = clamped

        engine?.takeIf { isEngineReady() }?.let { tts ->
            tts.setSpeechRate(clamped)
            publishState(tts)
        }

        if (persist) scope.launch { voicePreferences.setSpeechRate(clamped) }
        if (speakSample && changed) speak(appContext.getString(R.string.voice_sample))
    }

    private fun applyPitch(value: Float, persist: Boolean, speakSample: Boolean) {
        val clamped = SpeechTuning.clampPitch(value)
        val changed = speechPitch != clamped
        speechPitch = clamped

        engine?.takeIf { isEngineReady() }?.let { tts ->
            tts.setPitch(clamped)
            publishState(tts)
        }

        if (persist) scope.launch { voicePreferences.setSpeechPitch(clamped) }
        if (speakSample && changed) speak(appContext.getString(R.string.voice_sample))
    }

    private fun publishState(tts: TextToSpeech) {
        val voices = tts.voices.orEmpty()
            .map { it.toOption() }
            .sortedWith(
                compareByDescending<TtsVoiceOption> { it.isIndonesian }
                    .thenByDescending { !it.requiresNetwork }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            )

        val applied = appliedVoiceName?.let { name -> voices.firstOrNull { it.name == name } }
            ?: tts.voice?.toOption()

        _state.value = SpeechState(
            isReady = true,
            voices = voices,
            appliedVoice = applied,
            savedVoiceName = savedVoiceName,
            hasIndonesianVoice = voices.any { it.isIndonesian },
            speechRate = speechRate,
            speechPitch = speechPitch,
        )
    }

    private fun isEngineReady(): Boolean = synchronized(lock) { isReady }

    private fun speakNextIfIdle() {
        val utterance: String
        synchronized(lock) {
            if (!isReady || isSpeaking) return
            utterance = pendingUtterances.removeFirstOrNull() ?: return
            isSpeaking = true
        }

        requestAudioFocus()

        val result = engine?.speak(
            utterance,
            TextToSpeech.QUEUE_FLUSH,
            null,
            UTTERANCE_ID,
        ) ?: TextToSpeech.ERROR

        if (result != TextToSpeech.SUCCESS) {
            Log.w(TAG, "speak() was rejected: $result")
            diagnostics.warning(
                DiagnosticCode.TTS_SPEAK_REJECTED,
                "Mesin suara menolak permintaan bicara (kode=$result)",
            )
            synchronized(lock) { isSpeaking = false }
            abandonAudioFocus()
        }
    }

    private fun handleUtteranceFinished() {
        val hasMore: Boolean
        synchronized(lock) {
            isSpeaking = false
            hasMore = pendingUtterances.isNotEmpty()
        }
        if (hasMore) {
            speakNextIfIdle()
        } else {
            abandonAudioFocus()
        }
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        synchronized(lock) {
            if (hasAudioFocus) return
            hasAudioFocus =
                manager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        val shouldAbandon = synchronized(lock) {
            val wasHeld = hasAudioFocus
            hasAudioFocus = false
            wasHeld
        }
        if (shouldAbandon) {
            manager.abandonAudioFocusRequest(focusRequest)
        }
    }

    private fun Voice.toOption(): TtsVoiceOption = TtsVoiceOption(
        name = name,
        locale = locale,
        quality = quality,
        requiresNetwork = isNetworkConnectionRequired,
        isInstalled = !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED),
    )

    private fun String.normalizeForSpeech(maxLength: Int = MAX_SPOKEN_CHARS): String =
        replace(WHITESPACE_REGEX, " ")
            .trim()
            .let { text ->
                if (text.length <= maxLength) text else text.take(maxLength).trimEnd() + "…"
            }

    private companion object {
        const val TAG = "SpeechAnnouncer"
        const val UTTERANCE_ID = "alihsuara-utterance"
        const val MAX_QUEUED_UTTERANCES = 5
        const val MAX_SPOKEN_CHARS = 280
        const val MAX_INIT_ATTEMPTS = 3
        const val INIT_RETRY_DELAY_MS = 1_000L
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
