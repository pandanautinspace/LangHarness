package app.cinqpyat

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** A recording as a WAV file in memory. It is never written to the phone's storage. */
class Take(val wav: ByteArray, val quiet: Boolean) {
    val seconds get() = (wav.size - Wav.HEADER) / (Wav.RATE * 2)
}

object Wav {
    const val RATE = 16_000
    const val HEADER = 44

    /** 16-bit mono PCM with the header that says so. */
    fun of(pcm: ByteArray): ByteArray = ByteBuffer.allocate(HEADER + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(pcm.size).put(pcm).array()
}

/** Records the learner's own voice, so that Gemini can hear how they said it and not only which words. */
class Recorder(private val main: Handler) {
    private class Job(@Volatile var going: Boolean = true, @Volatile var wanted: Boolean = true)
    private var job: Job? = null
    private var track: AudioTrack? = null

    /** Calls back on the main thread: null without a usable microphone. Ends by itself after [MOST] seconds. */
    @SuppressLint("MissingPermission") // asked for by the screen
    fun start(done: (Take?) -> Unit) {
        cancel()
        val least = AudioRecord.getMinBufferSize(Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = if (least <= 0) null else listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC).firstNotNullOfOrNull { source ->
            runCatching { AudioRecord(source, Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(least * 2, Wav.RATE)) }.getOrNull()
                ?.let { r -> if (r.state == AudioRecord.STATE_INITIALIZED && runCatching { r.startRecording() }.isSuccess) r else { r.release(); null } }
        }
        if (mic == null) { done(null); return }
        val mine = Job().also { job = it }
        thread(name = "recorder", isDaemon = true) {
            val pcm = ByteArrayOutputStream()
            val buffer = ShortArray(1024)
            var loudest = 0.0
            try {
                while (mine.going && pcm.size() < Wav.RATE * 2 * MOST) {
                    val n = mic.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    var sum = 0.0
                    for (i in 0 until n) { val v = buffer[i].toInt(); pcm.write(v); pcm.write(v shr 8); sum += v.toDouble() * v }
                    if (n > 0) loudest = maxOf(loudest, sqrt(sum / n))
                }
            } finally {
                runCatching { mic.stop() }
                mic.release()
            }
            main.post { if (mine.wanted) done(Take(Wav.of(pcm.toByteArray()), loudest < QUIET)) }
        }
    }

    /** Ends the recording and hands it over. */
    fun finish() { job?.going = false }

    /** Ends whatever is going on and throws it away. */
    fun cancel() {
        job?.run { wanted = false; going = false }
        job = null
        track?.release()
        track = null
    }

    fun play(take: Take) {
        cancel()
        val size = take.wav.size - Wav.HEADER
        if (size <= 0) return
        track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Wav.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(size).build()
                .apply { write(take.wav, Wav.HEADER, size); play() }
        }.getOrNull()
    }

    companion object {
        const val MOST = 60
        private const val QUIET = 180.0
    }
}
