package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "SpeechRecognizerMgr"

class SpeechRecognizerManager(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeechError: (message: String, recoverable: Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            return null
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(listener)
            }
        }
        return recognizer
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
            _partialText.value = ""
        }

        override fun onBeginningOfSpeech() {
            _isListening.value = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            // Typical Android SpeechRecognizer rmsdB spans roughly -2..10 dB.
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _audioLevel.value = _audioLevel.value * 0.45f + normalized * 0.55f
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _audioLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _audioLevel.value = 0f
            val (message, recoverable) = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap to speak again." to true
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected." to true
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone." to false
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required." to false
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network error. Try again." to true
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine is busy. Retrying…" to true
                SpeechRecognizer.ERROR_CLIENT -> return // Ignored on intentional cancel()
                else -> "Speech recognition unavailable ($error)." to false
            }
            Log.w(TAG, "SpeechRecognizer error=$error: $message")
            onSpeechError(message, recoverable)
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _audioLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
            if (best.isNotEmpty()) {
                onFinalTranscript(best)
            } else {
                onSpeechError("Didn't catch that. Tap to speak again.", true)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                _partialText.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private var selectedLanguageTag: String = ""

    fun setLanguageTag(tag: String) {
        selectedLanguageTag = tag.trim()
    }

    fun startListening() {
        mainHandler.post {
            val sr = ensureRecognizer()
            if (sr == null) {
                _isListening.value = false
                onSpeechError("Speech recognition is not available on this device.", false)
                return@post
            }
            try {
                sr.cancel()
                val locale = if (selectedLanguageTag.isNotBlank()) {
                    Locale.forLanguageTag(selectedLanguageTag)
                } else {
                    Locale.getDefault()
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
                }
                _partialText.value = ""
                _audioLevel.value = 0.08f
                _isListening.value = true
                sr.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start listening", e)
                _isListening.value = false
                _audioLevel.value = 0f
                onSpeechError("Could not start microphone listener.", false)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "stopListening ignored", e)
            }
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    fun cancel() {
        mainHandler.post {
            try {
                recognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "cancel ignored", e)
            }
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""
        }
    }

    fun destroy() {
        mainHandler.post {
            try {
                recognizer?.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "destroy ignored", e)
            }
            recognizer = null
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }
}
