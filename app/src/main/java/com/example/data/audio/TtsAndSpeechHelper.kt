package com.example.data.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

class LanguageAudioController(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady by mutableStateOf(false)
    var isSpeaking by mutableStateOf(false)
        private set
    var isListening by mutableStateOf(false)
        private set
    var speechError by mutableStateOf<String?>(null)
        private set

    private var speechRecognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    this@LanguageAudioController.isSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    this@LanguageAudioController.isSpeaking = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    this@LanguageAudioController.isSpeaking = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    this@LanguageAudioController.isSpeaking = false
                }
            })
        }
    }

    fun speak(text: String, localeTag: String, slow: Boolean = false) {
        val engine = tts ?: return
        if (!ttsReady || text.isBlank()) return
        // Strip combining acute stress marks before TTS so engines pronounce Russian naturally
        val cleanedText = text.replace("\u0301", "")
        val locale = Locale.forLanguageTag(localeTag)
        engine.language = locale
        engine.setSpeechRate(if (slow) 0.72f else 0.96f)
        engine.speak(cleanedText, TextToSpeech.QUEUE_FLUSH, null, "slovo_${System.currentTimeMillis()}")
        isSpeaking = true
    }

    fun stopSpeaking() {
        tts?.stop()
        isSpeaking = false
    }

    fun startListening(
        localeTag: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        speechError = null
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            val msg = "Speech recognition is unavailable on this device. You can type your spoken phrase below to get Gemini feedback."
            speechError = msg
            onError(msg)
            return
        }
        try {
            stopSpeaking()
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "No clear speech heard. Try again or type what you said."
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Try again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for speaking practice."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network needed for speech recognition. Try typing below."
                        else -> "Could not recognize speech. Feel free to retry or type your response."
                    }
                    speechError = msg
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) {
                        onResult(best)
                    } else {
                        onError("No words captured. Please try speaking again.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            isListening = false
            val msg = "Unable to start microphone right now. You can type your response below."
            speechError = msg
            onError(msg)
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        isListening = false
    }

    fun release() {
        stopSpeaking()
        tts?.shutdown()
        tts = null
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }
}

@Composable
fun rememberLanguageAudioController(): LanguageAudioController {
    val context = LocalContext.current
    val controller = remember(context) { LanguageAudioController(context) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
