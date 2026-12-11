package app.kitchentranslator.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.kitchentranslator.Lang
import app.kitchentranslator.audio.MicCapture
import app.kitchentranslator.audio.MicSettings
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.Executors

/**
 * Backup engine. Audio comes from [MicCapture] (so it gets the same noise reduction and
 * automatic gain), and Vosk listens continuously with no session limit.
 */
class VoskSpeechEngine(private val context: Context) : SpeechEngine {

    override var mic = MicSettings()

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val models = mutableMapOf<Lang, Model>()
    private var capture: MicCapture? = null
    private var recognizer: Recognizer? = null
    private var listener: SpeechListener? = null
    private var generation = 0
    private var lastPartial = ""

    override fun start(lang: Lang, listener: SpeechListener) {
        stop()
        this.listener = listener
        val gen = ++generation
        val model = VoskModel.forLang(lang)
        if (!VoskModelStore.isInstalled(context, model)) {
            listener.onError("The Vosk ${lang.label} model isn't downloaded yet. Open Setup to download it.", true)
            return
        }
        listener.onStatus("Loading ${lang.label} speech model…")
        val settings = mic.copy(enhanced = true)
        worker.execute {
            try {
                val m = models.getOrPut(lang) { Model(VoskModelStore.modelDir(context, model).absolutePath) }
                val rec = Recognizer(m, MicCapture.SAMPLE_RATE.toFloat())
                main.post {
                    if (gen != generation) {
                        rec.close()
                        return@post
                    }
                    recognizer = rec
                    var frames = 0
                    val cap = MicCapture(
                        settings,
                        onFrame = { buf, n ->
                            // Runs on the capture thread.
                            synchronized(rec) {
                                if (rec.acceptWaveForm(buf, n)) {
                                    val text = parse(rec.result, "text")
                                    main.post { if (gen == generation) deliverFinal(text) }
                                } else if (++frames % 5 == 0) {
                                    val text = parse(rec.partialResult, "partial")
                                    main.post { if (gen == generation) deliverPartial(text) }
                                }
                            }
                        },
                        onLevel = { level -> main.post { if (gen == generation) this.listener?.onLevel(level) } },
                    )
                    if (cap.start()) {
                        capture = cap
                        listener.onStatus("Listening… (${lang.label}, Vosk)")
                    } else {
                        listener.onError("Couldn't open the microphone.", true)
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (gen == generation) listener.onError("Couldn't start Vosk: ${e.message}", true)
                }
            }
        }
    }

    private fun deliverPartial(text: String) {
        if (text.isNotBlank() && text != lastPartial) {
            lastPartial = text
            listener?.onPartial(text)
        }
    }

    private fun deliverFinal(text: String) {
        lastPartial = ""
        if (text.isNotBlank()) listener?.onFinal(text)
    }

    private fun parse(json: String?, key: String): String =
        runCatching { JSONObject(json ?: "{}").optString(key) }.getOrDefault("").trim()

    override fun stop() {
        generation++
        capture?.stop() // waits for the capture thread, so the recognizer is no longer in use
        capture = null
        recognizer?.let { runCatching { it.close() } }
        recognizer = null
        val p = lastPartial
        lastPartial = ""
        if (p.isNotBlank()) listener?.onFinal(p)
        listener?.onLevel(0f)
    }

    override fun setPaused(paused: Boolean) {
        capture?.paused = paused
        if (paused) {
            val p = lastPartial
            lastPartial = ""
            if (p.isNotBlank()) listener?.onFinal(p)
            recognizer?.let { rec -> synchronized(rec) { rec.reset() } }
        }
    }

    override fun release() {
        stop()
        listener = null
        worker.execute {
            models.values.forEach { runCatching { it.close() } }
            models.clear()
        }
        worker.shutdown()
    }
}
