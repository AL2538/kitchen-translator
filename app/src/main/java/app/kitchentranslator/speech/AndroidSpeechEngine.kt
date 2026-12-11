package app.kitchentranslator.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.kitchentranslator.Lang

/**
 * Uses the phone's own speech recogniser. On a Pixel this is Google's on-device model
 * (the same one used by Live Transcribe / Recorder), running fully offline once the
 * language packs are installed.
 *
 * To avoid any time limit it uses a "segmented session" (Android 13+): one long
 * session that reports each sentence as soon as the speaker pauses. If the
 * recogniser ever ends the session anyway, it is restarted immediately.
 */
class AndroidSpeechEngine(private val context: Context) : SpeechEngine {

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var lang: Lang = Lang.SPANISH
    private var listener: SpeechListener? = null
    private var wanted = false
    private var paused = false
    private var lastPartial = ""
    private var errorStreak = 0
    private val downloadsRequested = mutableSetOf<Lang>()

    val onDeviceAvailable: Boolean
        get() = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private fun createRecognizer(): SpeechRecognizer =
        if (onDeviceAvailable) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)

    override fun start(lang: Lang, listener: SpeechListener) {
        this.lang = lang
        this.listener = listener
        wanted = true
        paused = false
        errorStreak = 0
        lastPartial = ""
        if (!SpeechRecognizer.isRecognitionAvailable(context) && !onDeviceAvailable) {
            listener.onError("This phone has no speech recognizer. Switch to the Vosk engine in Setup.", true)
            wanted = false
            return
        }
        recreate()
        begin()
    }

    override fun stop() {
        wanted = false
        main.removeCallbacksAndMessages(null)
        flushPartial()
        recognizer?.cancel()
    }

    override fun setPaused(paused: Boolean) {
        if (this.paused == paused) return
        this.paused = paused
        main.removeCallbacksAndMessages(null)
        if (paused) {
            flushPartial()
            recognizer?.cancel()
        } else if (wanted) {
            begin()
        }
    }

    override fun release() {
        wanted = false
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        listener = null
    }

    private fun recreate() {
        recognizer?.destroy()
        recognizer = createRecognizer().also { it.setRecognitionListener(callbacks) }
    }

    private fun begin() {
        if (!wanted || paused) return
        val r = recognizer ?: createRecognizer().also {
            it.setRecognitionListener(callbacks)
            recognizer = it
        }
        r.startListening(buildIntent(lang, continuous = true))
    }

    private fun restartSoon(delayMs: Long = 0) {
        if (!wanted || paused) return
        main.postDelayed({ begin() }, delayMs)
    }

    private fun flushPartial() {
        val p = lastPartial
        lastPartial = ""
        if (p.isNotBlank()) listener?.onFinal(p)
    }

    private fun deliverFinal(results: Bundle?) {
        val text = results.firstText().ifBlank { lastPartial }
        lastPartial = ""
        if (text.isNotBlank()) listener?.onFinal(text)
    }

    private val callbacks = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listener?.onStatus("Listening… (${lang.label})")
        }

        override fun onBeginningOfSpeech() {
            errorStreak = 0
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val t = partialResults.firstText()
            if (t.isNotBlank()) {
                lastPartial = t
                listener?.onPartial(t)
            }
        }

        override fun onResults(results: Bundle?) {
            deliverFinal(results)
            restartSoon()
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            errorStreak = 0
            deliverFinal(segmentResults)
        }

        override fun onEndOfSegmentedSession() {
            flushPartial()
            restartSoon()
        }

        override fun onError(error: Int) {
            handleError(error)
        }
    }

    private fun handleError(error: Int) {
        if (!wanted || paused) return
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                // Normal: nobody spoke. Just keep listening.
                flushPartial()
                restartSoon()
                return
            }

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                wanted = false
                listener?.onError("Microphone permission is needed. Allow it in Setup.", true)
                return
            }

            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                wanted = false
                if (Build.VERSION.SDK_INT >= 33 && onDeviceAvailable && downloadsRequested.add(lang)) {
                    runCatching { recognizer?.triggerModelDownload(buildIntent(lang, continuous = false)) }
                    listener?.onError(
                        "The offline ${lang.label} speech pack isn't installed yet. A download was requested — connect to Wi-Fi, wait a minute, then try again (or use Setup).",
                        true,
                    )
                } else {
                    listener?.onError(
                        "The offline ${lang.label} speech pack isn't installed. Open Setup to download it, or switch to the Vosk engine.",
                        true,
                    )
                }
                return
            }
        }

        // Anything else: recover by recreating the recogniser, with a short back-off.
        errorStreak++
        flushPartial()
        if (errorStreak > 20) {
            wanted = false
            listener?.onError(
                "Speech recognition keeps failing (error $error). Check Setup, or switch to the Vosk engine.",
                true,
            )
            return
        }
        if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
            listener?.onStatus("Speech engine wanted internet — install the offline packs in Setup. Retrying…")
        }
        recreate()
        restartSoon(minOf(2000L, 150L * errorStreak))
    }

    // ---- Setup helpers -------------------------------------------------------------------

    enum class PackStatus(val label: String) {
        INSTALLED("Installed ✓"),
        DOWNLOADING("Downloading…"),
        AVAILABLE("Not installed — tap Download"),
        UNSUPPORTED("Not offered by this phone"),
        UNKNOWN("Unknown (Android 13+ needed to check)"),
    }

    /** Asks the on-device recogniser whether the offline pack for [lang] is installed. */
    fun checkPack(lang: Lang, onResult: (PackStatus) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || !onDeviceAvailable) {
            onResult(PackStatus.UNKNOWN)
            return
        }
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        r.checkRecognitionSupport(
            buildIntent(lang, continuous = false),
            { command -> main.post(command) },
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    fun List<String>.has() = any { matches(it, lang) }
                    val status = when {
                        support.installedOnDeviceLanguages.has() -> PackStatus.INSTALLED
                        support.pendingOnDeviceLanguages.has() -> PackStatus.DOWNLOADING
                        support.supportedOnDeviceLanguages.has() -> PackStatus.AVAILABLE
                        else -> PackStatus.UNSUPPORTED
                    }
                    r.destroy()
                    onResult(status)
                }

                override fun onError(error: Int) {
                    r.destroy()
                    onResult(PackStatus.UNKNOWN)
                }
            },
        )
    }

    fun downloadPack(lang: Lang) {
        if (Build.VERSION.SDK_INT < 33 || !onDeviceAvailable) return
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        runCatching { r.triggerModelDownload(buildIntent(lang, continuous = false)) }
        main.postDelayed({ r.destroy() }, 5000)
    }

    private fun matches(tag: String, lang: Lang): Boolean =
        tag.equals(lang.tag, ignoreCase = true) || tag.replace('_', '-').equals(lang.tag, ignoreCase = true)

    private fun buildIntent(lang: Lang, continuous: Boolean) =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (continuous && Build.VERSION.SDK_INT >= 33) {
                // One long session; each pause in speech produces a segment result.
                putExtra(
                    RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                )
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4L * 60 * 60 * 1000)
            }
        }

    private fun Bundle?.firstText(): String =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
}
