package app.cinqpyat

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Hearing {
    data class Words(val guesses: List<String>) : Hearing
    /** Nothing usable came through; worth another go. */
    data object Nothing : Hearing
    /** This phone can't recognise this language, so the learner judges their own attempt. */
    data object Unavailable : Hearing
}

interface Speech {
    /** Null while the engine is still starting. */
    fun hasVoice(lang: Lang): Boolean?
    fun say(text: String, lang: Lang, slow: Boolean = false, pitch: Float = 1f, then: () -> Unit = {})
    fun canHear(lang: Lang): Boolean
    fun listen(lang: Lang, result: (Hearing) -> Unit)
    fun stop()
    /** Records the learner for Gemini to listen to. Null when the microphone can't be used. */
    fun record(result: (Take?) -> Unit) = result(null)
    /** Ends a recording and hands it over; [stop] throws it away. */
    fun recorded() {}
    fun play(take: Take) {}
    /** Look for voices again, after a visit to the phone's settings. */
    fun refresh() {}
}

class DeviceSpeech(private val context: Context) : Speech {
    private val main = Handler(Looper.getMainLooper())
    private var voices by mutableStateOf<Map<Lang, Boolean>?>(null)
    private var tts: TextToSpeech? = null
    private var recogniser: SpeechRecognizer? = null
    private var hearing: ((Hearing) -> Unit)? = null
    private val deaf = mutableSetOf<Lang>()
    private val recorder = Recorder(main)
    private var saying = 0
    private var then: () -> Unit = {}

    init { start() }

    private fun start() {
        tts = TextToSpeech(context) { status ->
            main.post { if (status == TextToSpeech.SUCCESS) ready() else voices = Lang.entries.associateWith { false } }
        }
    }

    private fun ready() {
        val t = tts ?: return
        t.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = finished(id)
            @Deprecated("Deprecated in Java") override fun onError(id: String?) = finished(id)
        })
        voices = Lang.entries.associateWith { t.isLanguageAvailable(it.locale) >= TextToSpeech.LANG_AVAILABLE }
    }

    private fun finished(id: String?) {
        main.post { if (id == saying.toString()) { val f = then; then = {}; f() } }
    }

    override fun refresh() {
        val known = voices ?: return // still starting
        if (known.values.all { it }) return
        tts?.shutdown()
        start()
    }

    override fun hasVoice(lang: Lang) = voices?.get(lang)

    override fun say(text: String, lang: Lang, slow: Boolean, pitch: Float, then: () -> Unit) {
        val t = tts
        if (t == null || hasVoice(lang) != true) { then(); return }
        cancelListening()
        t.language = lang.locale
        t.setSpeechRate(if (slow) 0.6f else 0.92f)
        t.setPitch(pitch)
        this.then = then
        saying++
        t.speak(text.spoken(), TextToSpeech.QUEUE_FLUSH, null, saying.toString())
    }

    override fun canHear(lang: Lang) = lang !in deaf && SpeechRecognizer.isRecognitionAvailable(context)

    override fun listen(lang: Lang, result: (Hearing) -> Unit) {
        stop()
        if (!canHear(lang)) { result(Hearing.Unavailable); return }
        hearing = result
        recogniser = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    val guesses = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                    deliver(if (guesses.isEmpty()) Hearing.Nothing else Hearing.Words(guesses))
                }
                override fun onError(error: Int) = deliver(
                    when (error) {
                        // 12 and 13: language not supported, or not downloaded (API 31+).
                        12, 13 -> { deaf += lang; Hearing.Unavailable }
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Hearing.Unavailable
                        else -> Hearing.Nothing
                    },
                )
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(b: Bundle?) {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.locale.toLanguageTag())
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5),
            )
        }
    }

    private fun deliver(h: Hearing) {
        val f = hearing ?: return
        cancelListening()
        f(h)
    }

    private fun cancelListening() {
        hearing = null
        recogniser?.destroy()
        recogniser = null
        recorder.cancel()
    }

    override fun record(result: (Take?) -> Unit) { stop(); recorder.start(result) }
    override fun recorded() = recorder.finish()
    override fun play(take: Take) { stop(); recorder.play(take) }

    override fun stop() {
        then = {}
        tts?.stop()
        cancelListening()
    }
}
