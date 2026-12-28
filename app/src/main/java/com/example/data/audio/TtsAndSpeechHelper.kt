package com.example.data.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.min
import kotlin.math.sqrt

private const val SAMPLE_RATE = 16_000
private const val MAX_RECORD_SECONDS = 20
private const val MIN_RECORD_BYTES = SAMPLE_RATE * 2 / 2 // 0.5 seconds minimum
private const val QUIET_RMS_THRESHOLD = 180.0

class LanguageAudioController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady by mutableStateOf(false)
    var isSpeaking by mutableStateOf(false)
        private set

    var isRecording by mutableStateOf(false)
        private set
    var isPlayingRecording by mutableStateOf(false)
        private set
    var recordingLevel by mutableFloatStateOf(0f)
        private set
    var recordingSeconds by mutableIntStateOf(0)
        private set
    var hasRecording by mutableStateOf(false)
        private set
    var recordedWasTooQuiet by mutableStateOf(false)
        private set
    var speechError by mutableStateOf<String?>(null)
        private set

    @Volatile
    private var recordingFlag = false
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private var recordedPcm: ByteArray? = null
    private var recordedWav: ByteArray? = null
    private var audioTrack: AudioTrack? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { this@LanguageAudioController.isSpeaking = true }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { this@LanguageAudioController.isSpeaking = false }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { this@LanguageAudioController.isSpeaking = false }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post { this@LanguageAudioController.isSpeaking = false }
                }
            })
        }
    }

    fun speak(text: String, localeTag: String, slow: Boolean = false) {
        val engine = tts ?: return
        if (!ttsReady || text.isBlank()) return
        stopPlayingRecording()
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

    @SuppressLint("MissingPermission")
    fun startRecording(onError: (String) -> Unit) {
        speechError = null
        recordedWasTooQuiet = false

        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            val msg = "Microphone permission is required to record your voice."
            speechError = msg
            onError(msg)
            return
        }

        stopSpeaking()
        stopPlayingRecording()
        stopRecording()

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
            val msg = "Microphone recording isn't supported on this device."
            speechError = msg
            onError(msg)
            return
        }

        val bufferSize = maxOf(minBuf * 2, SAMPLE_RATE / 2)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (_: Exception) {
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            } catch (_: Exception) {
                null
            }
        }

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder?.release()
            val msg = "Could not access microphone right now. You can type your phrase below instead."
            speechError = msg
            onError(msg)
            return
        }

        audioRecord = recorder
        recordedPcm = null
        recordedWav = null
        hasRecording = false
        recordingSeconds = 0
        recordingLevel = 0f
        recordingFlag = true
        isRecording = true

        try {
            recorder.startRecording()
        } catch (e: Exception) {
            recordingFlag = false
            isRecording = false
            recorder.release()
            audioRecord = null
            val msg = "Unable to start recording. Try again or type below."
            speechError = msg
            onError(msg)
            return
        }

        val maxBytes = SAMPLE_RATE * 2 * MAX_RECORD_SECONDS
        recordThread = Thread({
            val pcmOut = ByteArrayOutputStream()
            val buffer = ShortArray(1024)
            var peakRms = 0.0
            var lastSecReported = 0
            val startTime = System.currentTimeMillis()

            try {
                while (recordingFlag && pcmOut.size() < maxBytes) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = buffer[i].toInt()
                            pcmOut.write(s and 0xFF)
                            pcmOut.write((s shr 8) and 0xFF)
                            sumSq += (s * s).toDouble()
                        }
                        val rms = sqrt(sumSq / read)
                        if (rms > peakRms) peakRms = rms
                        val normLevel = min(1f, (rms / 6500.0).toFloat())
                        val sec = ((System.currentTimeMillis() - startTime) / 1000L).toInt()
                        mainHandler.post {
                            recordingLevel = normLevel
                            if (sec != lastSecReported) {
                                lastSecReported = sec
                                recordingSeconds = sec
                            }
                        }
                    } else if (read < 0) {
                        break
                    }
                }
            } finally {
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
                if (audioRecord === recorder) audioRecord = null
            }

            val pcmBytes = pcmOut.toByteArray()
            recordingFlag = false
            mainHandler.post {
                isRecording = false
                recordingLevel = 0f
                if (pcmBytes.size < MIN_RECORD_BYTES) {
                    hasRecording = false
                    recordedPcm = null
                    recordedWav = null
                    speechError = "Recording was too short. Hold and speak the full phrase."
                    onError(speechError!!)
                } else {
                    recordedPcm = pcmBytes
                    recordedWav = buildWavBytes(pcmBytes, SAMPLE_RATE)
                    recordedWasTooQuiet = peakRms < QUIET_RMS_THRESHOLD
                    hasRecording = true
                    if (recordedWasTooQuiet) {
                        speechError = "Audio sounded very quiet. You can still submit it or record closer to the mic."
                    } else {
                        speechError = null
                    }
                }
            }
        }, "SlovoAudioRecorder").apply {
            isDaemon = true
            start()
        }
    }

    fun stopRecording() {
        recordingFlag = false
        isRecording = false
    }

    fun getRecordedWavBytes(): ByteArray? = recordedWav

    fun clearRecording() {
        stopRecording()
        stopPlayingRecording()
        recordedPcm = null
        recordedWav = null
        hasRecording = false
        recordedWasTooQuiet = false
        recordingSeconds = 0
        speechError = null
    }

    fun playRecording() {
        val pcm = recordedPcm ?: return
        if (pcm.isEmpty()) return
        stopSpeaking()
        stopPlayingRecording()

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Exception) {
            null
        } ?: return

        audioTrack = track
        track.write(pcm, 0, pcm.size)
        isPlayingRecording = true
        track.setNotificationMarkerPosition(pcm.size / 2)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack?) {
                mainHandler.post {
                    if (audioTrack === track) {
                        stopPlayingRecording()
                    }
                }
            }

            override fun onPeriodicNotification(t: AudioTrack?) {}
        }, mainHandler)
        try {
            track.play()
        } catch (_: Exception) {
            stopPlayingRecording()
        }
    }

    fun stopPlayingRecording() {
        val track = audioTrack
        audioTrack = null
        isPlayingRecording = false
        if (track != null) {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            track.release()
        }
    }

    fun release() {
        stopRecording()
        stopPlayingRecording()
        stopSpeaking()
        tts?.shutdown()
        tts = null
    }

    private fun buildWavBytes(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36

        val out = ByteBuffer.allocate(44 + pcmData.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(totalDataLen)
        out.put("WAVE".toByteArray(Charsets.US_ASCII))
        out.put("fmt ".toByteArray(Charsets.US_ASCII))
        out.putInt(16) // PCM chunk size
        out.putShort(1.toShort()) // PCM format
        out.putShort(channels.toShort())
        out.putInt(sampleRate)
        out.putInt(byteRate)
        out.putShort(blockAlign.toShort())
        out.putShort(bitsPerSample.toShort())
        out.put("data".toByteArray(Charsets.US_ASCII))
        out.putInt(pcmData.size)
        out.put(pcmData)
        return out.array()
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
