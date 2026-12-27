package com.promax.mode.voice
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.sin

enum class VoicePreset(val title: String, val speed: Float) {
    NATURAL("Natural", 1f), DEEP("Deep", 0.82f), CHIPMUNK("Chipmunk", 1.22f),
    ROBOT("Robot", 1f), ECHO("Echo", 1f)
}
class VoiceEffectEngine(private val context: Context) {
    companion object { private const val RATE = 44100 }
    @Volatile private var running = false
    @Volatile private var preset = VoicePreset.NATURAL
    private var worker: Thread? = null
    fun start(effect: VoicePreset) {
        if (running) stop()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Microphone permission is required.")
        preset = effect
        running = true
        worker = Thread({ loop() }, "GameSpaceMicPreview").also { it.start() }
    }
    fun stop() {
        running = false
        runCatching { worker?.join(700) }
        worker = null
    }
    private fun loop() {
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) { running = false; return }
        val size = (minimum * 2).coerceAtLeast(4096)
        var input: AudioRecord? = null
        var output: AudioTrack? = null
        var aec: AcousticEchoCanceler? = null
        var ns: NoiseSuppressor? = null
        var agc: AutomaticGainControl? = null
        try {
            input = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, size)
            output = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STREAM).build()
            if (AcousticEchoCanceler.isAvailable()) aec = AcousticEchoCanceler.create(input.audioSessionId)
            if (NoiseSuppressor.isAvailable()) ns = NoiseSuppressor.create(input.audioSessionId)
            if (AutomaticGainControl.isAvailable()) agc = AutomaticGainControl.create(input.audioSessionId)
            aec?.enabled = true; ns?.enabled = true; agc?.enabled = true
            output.playbackRate = (RATE * preset.speed).toInt()
            input.startRecording()
            output.play()
            val source = ShortArray(size / 2)
            val processed = ShortArray(size / 2)
            var index = 0L
            var previous = 0.0
            while (running) {
                val count = input.read(source, 0, source.size)
                if (count <= 0) continue
                val selected = preset
                for (i in 0 until count) {
                    var sample = source[i] / 32768.0 * 1.30
                    when (selected) {
                        VoicePreset.ROBOT -> sample *= sin(2.0 * PI * 72.0 * index / RATE)
                        VoicePreset.ECHO -> sample += previous * 0.40
                        VoicePreset.DEEP -> sample = sample * 0.90 + previous * 0.10
                        VoicePreset.CHIPMUNK -> sample *= 1.12
                        VoicePreset.NATURAL -> Unit
                    }
                    previous = sample
                    processed[i] = (sample.coerceIn(-0.95, 0.95) * 32767.0).toInt().toShort()
                    index++
                }
                output.write(processed, 0, count)
            }
        } catch (_: Exception) { running = false }
        finally {
            runCatching { input?.stop() }; runCatching { input?.release() }
            runCatching { output?.stop() }; runCatching { output?.release() }
            runCatching { aec?.release() }; runCatching { ns?.release() }; runCatching { agc?.release() }
        }
    }
}
