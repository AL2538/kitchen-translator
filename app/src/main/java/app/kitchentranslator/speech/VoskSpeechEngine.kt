package app.kitchentranslator.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.kitchentranslator.Lang
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.util.concurrent.Executors

/** Backup engine. Vosk listens continuously by design, with no session limit. */
class VoskSpeechEngine(private val context: Context) : SpeechEngine {

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val models = mutableMapOf<Lang, Model>()
    private var service: SpeechService? = null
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
        worker.execute {
            try {
                val m = models.getOrPut(lang) { Model(VoskModelStore.modelDir(context, model).absolutePath) }
                val rec = Recognizer(m, 16000f)
                main.post {
                    if (gen != generation) {
                        rec.close()
                        return@post
                    }
                    val svc = SpeechService(rec, 16000f)
                    service = svc
                    svc.startListening(callbacks(gen))
                    listener.onStatus("Listening… (${lang.label}, Vosk)")
                }
            } catch (e: Exception) {
                main.post {
                    if (gen == generation) listener.onError("Couldn't start Vosk: ${e.message}", true)
                }
            }
        }
    }

    private fun callbacks(gen: Int) = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            if (gen != generation) return
            val t = parse(hypothesis, "partial")
            if (t.isNotBlank() && t != lastPartial) {
                lastPartial = t
                listener?.onPartial(t)
            }
        }

        override fun onResult(hypothesis: String?) {
            if (gen != generation) return
            lastPartial = ""
            val t = parse(hypothesis, "text")
            if (t.isNotBlank()) listener?.onFinal(t)
        }

        override fun onFinalResult(hypothesis: String?) = onResult(hypothesis)

        override fun onError(exception: Exception?) {
            if (gen != generation) return
            listener?.onError("Vosk error: ${exception?.message}", true)
        }

        override fun onTimeout() {}
    }

    private fun parse(json: String?, key: String): String =
        runCatching { JSONObject(json ?: "{}").optString(key) }.getOrDefault("").trim()

    override fun stop() {
        generation++
        val p = lastPartial
        lastPartial = ""
        if (p.isNotBlank()) listener?.onFinal(p)
        service?.let {
            it.stop()
            it.shutdown()
        }
        service = null
    }

    override fun setPaused(paused: Boolean) {
        service?.setPause(paused)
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
