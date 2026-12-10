package com.example.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class HologramVoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    PAUSED_BY_AUDIO_FOCUS
}

class VoiceEngine(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _voiceState = MutableStateFlow(HologramVoiceState.IDLE)
    val voiceState: StateFlow<HologramVoiceState> = _voiceState.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _isMicActive = MutableStateFlow(false)
    val isMicActive: StateFlow<Boolean> = _isMicActive.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var continuousMode = true
    private var wakePhraseRequired = false
    private var preferredLang = "auto"
    private var voicePitch = 1.02f
    private var voiceRate = 0.98f
    private var pausedForExternalAudio = false
    private var isRestartScheduled = false

    private var speechPulseRunnable: Runnable? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (_isMicActive.value || _voiceState.value == HologramVoiceState.SPEAKING) {
                    pausedForExternalAudio = _isMicActive.value
                    stopSpeakingOnly()
                    stopRecognizerInternal()
                    _voiceState.value = HologramVoiceState.PAUSED_BY_AUDIO_FOCUS
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedForExternalAudio && _isMicActive.value) {
                    pausedForExternalAudio = false
                    scheduleListenRestart(350)
                }
            }
        }
    }

    private var focusRequest: AudioFocusRequest? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                selectBestNaturalVoice("en")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            _voiceState.value = HologramVoiceState.SPEAKING
                            startSpeakingPulseAnimation()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            stopSpeakingPulseAnimation()
                            _audioLevel.value = 0f
                            if (_isMicActive.value && continuousMode && !pausedForExternalAudio) {
                                scheduleListenRestart(280)
                            } else {
                                _voiceState.value = HologramVoiceState.IDLE
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onDone(utteranceId)
                    }
                })
            }
        }
    }

    fun updateSettings(
        continuous: Boolean,
        wakeRequired: Boolean,
        languageCode: String,
        pitch: Float,
        rate: Float
    ) {
        continuousMode = continuous
        wakePhraseRequired = wakeRequired
        preferredLang = languageCode
        voicePitch = pitch.coerceIn(0.6f, 1.5f)
        voiceRate = rate.coerceIn(0.6f, 1.6f)
        tts?.setPitch(voicePitch)
        tts?.setSpeechRate(voiceRate)
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun startListeningLoop() {
        if (!hasMicPermission()) return
        mainHandler.post {
            _isMicActive.value = true
            pausedForExternalAudio = false
            requestMicAudioFocus()
            startRecognizerInternal()
        }
    }

    fun stopListeningLoop() {
        mainHandler.post {
            _isMicActive.value = false
            pausedForExternalAudio = false
            isRestartScheduled = false
            stopRecognizerInternal()
            abandonAudioFocus()
            _partialTranscript.value = ""
            if (_voiceState.value != HologramVoiceState.SPEAKING) {
                _voiceState.value = HologramVoiceState.IDLE
            }
        }
    }

    fun setProcessingState() {
        mainHandler.post {
            if (_voiceState.value != HologramVoiceState.SPEAKING) {
                _voiceState.value = HologramVoiceState.PROCESSING
            }
        }
    }

    fun speak(text: String, langCode: String) {
        val clean = text
            .replace(Regex("\\[.*?\\]"), "")
            .replace("•", ",")
            .trim()
        if (clean.isBlank() || !ttsReady) {
            if (_isMicActive.value && continuousMode) scheduleListenRestart(250)
            return
        }

        mainHandler.post {
            // Release mic cleanly before speaking so TTS doesn't hear itself
            stopRecognizerInternal()
            selectBestNaturalVoice(langCode)
            tts?.setPitch(voicePitch)
            tts?.setSpeechRate(voiceRate)
            val id = UUID.randomUUID().toString()
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun stopSpeakingOnly() {
        mainHandler.post {
            tts?.stop()
            stopSpeakingPulseAnimation()
            _audioLevel.value = 0f
            if (_isMicActive.value && continuousMode && !pausedForExternalAudio) {
                scheduleListenRestart(220)
            } else if (!_isMicActive.value) {
                _voiceState.value = HologramVoiceState.IDLE
            }
        }
    }

    private fun selectBestNaturalVoice(langCode: String) {
        val engine = tts ?: return
        val targetLocale = when (langCode) {
            "hi" -> Locale("hi", "IN")
            "ur" -> Locale("ur", "PK")
            else -> Locale("en", "IN")
        }
        val res = engine.setLanguage(targetLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.US
        }
        try {
            val bestVoice = engine.voices
                ?.filter { it.locale.language == targetLocale.language && !it.isNetworkConnectionRequired }
                ?.maxByOrNull { it.quality }
                ?: engine.voices?.filter { it.locale.language == "en" }?.maxByOrNull { it.quality }
            if (bestVoice != null) engine.voice = bestVoice
        } catch (_: Exception) {
        }
    }

    private fun startRecognizerInternal() {
        if (!_isMicActive.value || pausedForExternalAudio) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _voiceState.value = HologramVoiceState.IDLE
            return
        }
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _voiceState.value = HologramVoiceState.LISTENING
                    }

                    override fun onBeginningOfSpeech() {
                        _voiceState.value = HologramVoiceState.LISTENING
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _audioLevel.value = norm
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _audioLevel.value = 0f
                        _voiceState.value = HologramVoiceState.PROCESSING
                    }

                    override fun onError(error: Int) {
                        _audioLevel.value = 0f
                        _partialTranscript.value = ""
                        if (_isMicActive.value && continuousMode && !pausedForExternalAudio &&
                            _voiceState.value != HologramVoiceState.SPEAKING
                        ) {
                            val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 550L else 280L
                            scheduleListenRestart(delay)
                        } else {
                            _voiceState.value = HologramVoiceState.IDLE
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _audioLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""
                        if (text.isNotBlank()) {
                            handleSpokenTranscript(text)
                        } else if (_isMicActive.value && continuousMode) {
                            scheduleListenRestart(240)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!partial.isNullOrBlank()) {
                            _partialTranscript.value = partial
                            // Instant interrupt if user says "JANI stop"
                            val pLower = partial.lowercase()
                            if (pLower.contains("jani stop") || pLower == "stop") {
                                stopSpeakingOnly()
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val recLocale = when (preferredLang) {
                "hi" -> "hi-IN"
                "ur" -> "ur-PK"
                else -> Locale.getDefault().toLanguageTag()
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, recLocale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                // Extended silence timeouts so JANI never cuts off user mid-sentence at 5 seconds
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
            }
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            if (_isMicActive.value && continuousMode) scheduleListenRestart(700)
        }
    }

    private fun handleSpokenTranscript(text: String) {
        val lower = text.lowercase()
        if (lower.contains("jani stop")) {
            stopSpeakingOnly()
            return
        }
        if (lower.contains("jani off")) {
            onTranscriptReady("jani off")
            return
        }

        if (wakePhraseRequired) {
            val wakeIndex = lower.indexOf("jani suno")
            val altWakeIndex = lower.indexOf("jani")
            val cleaned = when {
                wakeIndex >= 0 -> text.substring(wakeIndex + "jani suno".length).trim()
                altWakeIndex >= 0 -> text.substring(altWakeIndex + "jani".length).trim()
                else -> {
                    if (_isMicActive.value && continuousMode) scheduleListenRestart(220)
                    return
                }
            }
            if (cleaned.isBlank()) {
                speak("Ji, main sun raha hoon. Hukum karein.", "ur")
                return
            }
            _voiceState.value = HologramVoiceState.PROCESSING
            onTranscriptReady(cleaned)
        } else {
            val cleaned = text.replace(Regex("(?i)^jani suno[, ]*"), "").trim()
            if (cleaned.isBlank()) {
                speak("Ji, main sun raha hoon.", "ur")
                return
            }
            _voiceState.value = HologramVoiceState.PROCESSING
            onTranscriptReady(cleaned)
        }
    }

    private fun stopRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun scheduleListenRestart(delayMs: Long) {
        if (isRestartScheduled || !_isMicActive.value || pausedForExternalAudio) return
        isRestartScheduled = true
        mainHandler.postDelayed({
            isRestartScheduled = false
            if (_isMicActive.value && !pausedForExternalAudio && _voiceState.value != HologramVoiceState.SPEAKING) {
                startRecognizerInternal()
            }
        }, delayMs)
    }

    private fun startSpeakingPulseAnimation() {
        stopSpeakingPulseAnimation()
        var phase = 0f
        speechPulseRunnable = object : Runnable {
            override fun run() {
                if (_voiceState.value == HologramVoiceState.SPEAKING) {
                    phase += 0.35f
                    val level = (0.48f + 0.42f * kotlin.math.sin(phase.toDouble()).toFloat()).coerceIn(0.1f, 1f)
                    _audioLevel.value = level
                    mainHandler.postDelayed(this, 60L)
                }
            }
        }
        mainHandler.post(speechPulseRunnable!!)
    }

    private fun stopSpeakingPulseAnimation() {
        speechPulseRunnable?.let { mainHandler.removeCallbacks(it) }
        speechPulseRunnable = null
    }

    private fun requestMicAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
    }

    fun destroy() {
        stopSpeakingPulseAnimation()
        stopListeningLoop()
        tts?.shutdown()
        tts = null
    }
}
