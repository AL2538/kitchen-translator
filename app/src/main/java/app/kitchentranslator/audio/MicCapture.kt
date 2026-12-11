package app.kitchentranslator.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Microphone settings the user can change in Setup. */
data class MicSettings(
    /** Route the mic through the app's own processing (below). If off, the speech engine uses the raw mic. */
    val enhanced: Boolean = true,
    /** Phone's hardware noise suppression + echo cancelling (the "phone call" mic path). */
    val noiseReduction: Boolean = true,
    /** Cut low rumble from fans, hoods, dishwashers and compressors (high-pass at 120 Hz). */
    val rumbleFilter: Boolean = true,
    /** Automatically turn quiet / far-away voices up, and loud ones down. */
    val autoGain: Boolean = true,
    /** Maximum boost (or the fixed boost when [autoGain] is off), in dB. */
    val boostDb: Float = 24f,
)

/**
 * Reads the microphone itself (16 kHz mono PCM) and cleans the signal up before it reaches the
 * speech recogniser:
 *  1. platform noise suppressor / echo canceller / gain control effects (hardware DSP on Pixel),
 *  2. a 120 Hz high-pass filter to remove kitchen rumble,
 *  3. a speech-aware automatic gain control that lifts soft or distant voices without
 *     pumping up background noise during silence,
 *  4. a soft limiter so loud voices never clip.
 * Each processed 20 ms frame is handed to [onFrame] on the capture thread.
 */
class MicCapture(
    private val settings: MicSettings,
    private val onFrame: (ShortArray, Int) -> Unit,
    private val onLevel: (Float) -> Unit,
) {
    companion object {
        const val SAMPLE_RATE = 16000
        private const val FRAME = SAMPLE_RATE / 50 // 20 ms
        private const val TARGET_RMS = 0.12f       // about -18 dBFS
        private const val NOISE_CEILING = 0.04f    // don't boost background noise above this
    }

    @Volatile private var running = false

    /** While paused (phone is talking) frames are still read but not delivered, and the gain is frozen. */
    @Volatile var paused = false

    private var thread: Thread? = null
    private val effects = mutableListOf<AudioEffect>()

    // High-pass biquad state & coefficients
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f

    private val maxGain = 10f.pow(settings.boostDb / 20f)
    private var gain = if (settings.autoGain) 1f else maxGain
    private var noiseFloor = 0.003f

    init {
        // Butterworth high-pass, fc = 120 Hz, Q = 0.707
        val w0 = 2.0 * PI * 120.0 / SAMPLE_RATE
        val alpha = sin(w0) / (2 * 0.7071)
        val cw = cos(w0)
        val a0 = 1 + alpha
        b0 = ((1 + cw) / 2 / a0).toFloat()
        b1 = (-(1 + cw) / a0).toFloat()
        b2 = b0
        a1 = (-2 * cw / a0).toFloat()
        a2 = ((1 - alpha) / a0).toFloat()
    }

    /** Returns false if the microphone couldn't be opened. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val source = if (settings.noiseReduction) MediaRecorder.AudioSource.VOICE_COMMUNICATION
        else MediaRecorder.AudioSource.VOICE_RECOGNITION
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = try {
            AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, SAMPLE_RATE))
        } catch (e: Exception) {
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        val session = record.audioSessionId
        if (settings.noiseReduction) {
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(session)?.let { it.enabled = true; effects += it }
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(session)?.let { it.enabled = true; effects += it }
        }
        if (settings.autoGain && AutomaticGainControl.isAvailable()) {
            AutomaticGainControl.create(session)?.let { it.enabled = true; effects += it }
        }
        running = true
        thread = Thread({ loop(record) }, "mic-capture").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        return true
    }

    fun stop() {
        running = false
        thread?.let { if (it !== Thread.currentThread()) it.join(1000) }
        thread = null
    }

    private fun loop(record: AudioRecord) {
        val buf = ShortArray(FRAME)
        var frameCount = 0
        try {
            record.startRecording()
            while (running) {
                val n = record.read(buf, 0, FRAME)
                if (n <= 0) continue
                val level = process(buf, n)
                if (++frameCount % 3 == 0) onLevel(level)
                if (!paused) onFrame(buf, n)
            }
        } catch (_: Exception) {
        } finally {
            runCatching { record.stop() }
            record.release()
            effects.forEach { runCatching { it.release() } }
            effects.clear()
            onLevel(0f)
        }
    }

    /** Processes the frame in place and returns its output level 0..1 for the meter. */
    private fun process(buf: ShortArray, n: Int): Float {
        val samples = FloatArray(n)
        var sumSq = 0.0
        for (i in 0 until n) {
            var x = buf[i] / 32768f
            if (settings.rumbleFilter) {
                val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1; x1 = x; y2 = y1; y1 = y
                x = y
            }
            samples[i] = x
            sumSq += x * x
        }
        val rms = sqrt(sumSq / n).toFloat()

        val startGain = gain
        if (settings.autoGain && !paused) {
            // Track the background noise level: falls quickly, rises slowly.
            noiseFloor = if (rms < noiseFloor) noiseFloor * 0.9f + rms * 0.1f
            else noiseFloor * 0.998f + rms * 0.002f
            noiseFloor = noiseFloor.coerceIn(0.0002f, 0.2f)

            val isSpeech = rms > noiseFloor * 2.5f && rms > 0.0015f
            // Never lift the background noise above NOISE_CEILING: boosting noise doesn't help recognition.
            val noiseCap = max(1f, NOISE_CEILING / noiseFloor)
            val desired = if (isSpeech) min(min(TARGET_RMS / rms, maxGain), noiseCap).coerceAtLeast(0.5f)
            else min(gain, noiseCap)
            // Turn down fast (no clipping), turn up gently (no pumping).
            gain += (desired - gain) * if (desired < gain) 0.4f else 0.06f
        }
        val endGain = gain

        var outSq = 0.0
        for (i in 0 until n) {
            val g = startGain + (endGain - startGain) * i / n
            var y = samples[i] * g
            val a = abs(y)
            if (a > 0.7f) y = (if (y > 0) 1f else -1f) * (0.7f + 0.3f * tanh((a - 0.7f) / 0.3f))
            outSq += y * y
            buf[i] = (y * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        val outRms = sqrt(outSq / n)
        val db = if (outRms > 1e-6) 20 * log10(outRms) else -100.0
        return ((db + 60) / 60).toFloat().coerceIn(0f, 1f)
    }
}
