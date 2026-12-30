package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.TtsVoiceOption
import com.example.data.VoiceConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "TextToSpeechMgr"

class TextToSpeechManager(
    context: Context,
    private val onAllSpeechFinished: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceOption>> = _availableVoices.asStateFlow()

    private var activeUtterances = 0
    private var streamCompleted = false
    private val spokenBuffer = StringBuilder()

    private var currentRate = 1.0f
    private var currentPitch = 1.0f
    private var currentVoiceName = ""

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                tts?.language = Locale.getDefault()
                tts?.setSpeechRate(currentRate)
                tts?.setPitch(currentPitch)
                loadVoices()
                if (currentVoiceName.isNotBlank()) {
                    applyVoiceByName(currentVoiceName)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            _isSpeaking.value = true
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            activeUtterances = (activeUtterances - 1).coerceAtLeast(0)
                            if (activeUtterances == 0 && streamCompleted) {
                                _isSpeaking.value = false
                                onAllSpeechFinished()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            activeUtterances = (activeUtterances - 1).coerceAtLeast(0)
                            if (activeUtterances == 0 && streamCompleted) {
                                _isSpeaking.value = false
                                onAllSpeechFinished()
                            } else if (activeUtterances == 0) {
                                _isSpeaking.value = false
                            }
                        }
                    }
                })
                Log.d(TAG, "TextToSpeech initialized with ${_availableVoices.value.size} voices.")
            } else {
                Log.e(TAG, "TextToSpeech init failed with status=$status")
            }
        }
    }

    private fun loadVoices() {
        val engine = tts ?: return
        val voices = try {
            engine.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired || it.quality >= 300 }
                .filter { it.locale.language.equals(Locale.getDefault().language, ignoreCase = true) || it.locale.language == "en" }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }.thenBy { it.name })
                .take(18)
                .mapIndexed { idx, v ->
                    val region = v.locale.displayCountry.ifBlank { v.locale.language.uppercase() }
                    val friendly = when {
                        v.name.contains("female", ignoreCase = true) -> "Voice ${idx + 1} · Clear"
                        v.name.contains("male", ignoreCase = true) -> "Voice ${idx + 1} · Warm"
                        else -> "Voice ${idx + 1} · ${region}"
                    }
                    TtsVoiceOption(
                        name = v.name,
                        displayLabel = friendly,
                        localeLabel = v.locale.displayName,
                        quality = v.quality,
                    )
                }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enumerate TTS voices", e)
            emptyList()
        }
        _availableVoices.value = voices
    }

    fun applyConfig(config: VoiceConfig) {
        currentRate = config.speechRate.coerceIn(0.6f, 1.8f)
        currentPitch = config.pitch.coerceIn(0.6f, 1.6f)
        currentVoiceName = config.voiceName
        if (!isInitialized) return
        val locale = if (config.languageTag.isNotBlank()) {
            Locale.forLanguageTag(config.languageTag)
        } else {
            Locale.getDefault()
        }
        try {
            val avail = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                tts?.language = locale
            } else {
                Log.w(TAG, "TTS locale $locale unavailable (code=$avail); keeping current language")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to set TTS locale $locale", e)
        }
        tts?.setSpeechRate(currentRate)
        tts?.setPitch(currentPitch)
        if (config.voiceName.isNotBlank()) {
            applyVoiceByName(config.voiceName)
        }
    }

    private fun applyVoiceByName(name: String) {
        val match = tts?.voices?.firstOrNull { it.name == name } ?: return
        try {
            tts?.voice = match
        } catch (e: Exception) {
            Log.w(TAG, "Could not set voice $name", e)
        }
    }

    fun beginStream() {
        mainHandler.post {
            stopInternal()
            spokenBuffer.clear()
            streamCompleted = false
            activeUtterances = 0
        }
    }

    fun pushStreamDelta(delta: String) {
        if (!isInitialized || delta.isEmpty()) return
        mainHandler.post {
            spokenBuffer.append(delta)
            // Speak each complete sentence as soon as it arrives for responsive voice chat.
            while (true) {
                val content = spokenBuffer.toString()
                val splitIdx = findSentenceBoundary(content)
                if (splitIdx < 0) break
                val sentence = content.substring(0, splitIdx + 1).trim()
                spokenBuffer.delete(0, splitIdx + 1)
                enqueueSentence(sentence)
            }
        }
    }

    fun endStream() {
        mainHandler.post {
            streamCompleted = true
            val remainder = spokenBuffer.toString().trim()
            spokenBuffer.clear()
            if (remainder.isNotEmpty()) {
                enqueueSentence(remainder)
            }
            if (activeUtterances == 0) {
                _isSpeaking.value = false
                onAllSpeechFinished()
            }
        }
    }

    fun speakFullText(text: String) {
        mainHandler.post {
            if (!isInitialized || tts == null || text.isBlank()) {
                _isSpeaking.value = false
                onAllSpeechFinished()
                return@post
            }
            stopInternal()
            spokenBuffer.clear()
            streamCompleted = true
            activeUtterances = 0
            val cleaned = cleanForSpeech(text)
            if (cleaned.isNotEmpty()) {
                enqueueSentence(cleaned)
                if (activeUtterances == 0) {
                    _isSpeaking.value = false
                    onAllSpeechFinished()
                }
            } else {
                _isSpeaking.value = false
                onAllSpeechFinished()
            }
        }
    }

    private fun findSentenceBoundary(text: String): Int {
        if (text.length < 28) return -1
        for (i in 18 until text.length) {
            val ch = text[i]
            val isTerminator = ch == '.' || ch == '!' || ch == '?' || ch == '\n'
            if (isTerminator) {
                val next = text.getOrNull(i + 1)
                if (next == null || next.isWhitespace()) {
                    return i
                }
            }
        }
        return if (text.length > 160) text.lastIndexOf(' ').takeIf { it > 40 } ?: -1 else -1
    }

    private fun enqueueSentence(raw: String) {
        val cleaned = cleanForSpeech(raw)
        if (cleaned.isEmpty()) return
        val engine = tts ?: return
        val utteranceId = UUID.randomUUID().toString()
        activeUtterances++
        _isSpeaking.value = true
        val res = engine.speak(cleaned, TextToSpeech.QUEUE_ADD, null, utteranceId)
        if (res != TextToSpeech.SUCCESS) {
            activeUtterances = (activeUtterances - 1).coerceAtLeast(0)
            if (activeUtterances == 0) _isSpeaking.value = false
        }
    }

    private fun cleanForSpeech(input: String): String {
        return input
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("\\*\\*([^*]*)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]*)\\*"), "$1")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("https?://\\S+"), "link")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stopInternal() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "tts.stop ignored", e)
        }
        activeUtterances = 0
        streamCompleted = true
        spokenBuffer.clear()
        _isSpeaking.value = false
    }

    fun stop() {
        mainHandler.post { stopInternal() }
    }

    fun shutdown() {
        mainHandler.post {
            stopInternal()
            try {
                tts?.shutdown()
            } catch (e: Exception) {
                Log.w(TAG, "tts.shutdown ignored", e)
            }
            tts = null
            isInitialized = false
        }
    }
}
