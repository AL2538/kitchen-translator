package app.kitchentranslator

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Text-to-speech using the phone's (offline) voices. */
class Speaker(context: Context, private val onReady: (Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val doneCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val ids = AtomicLong()
    var ready = false
        private set

    var rate = 0.95f

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        val ok = ready
        main.post { onReady(ok) }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = finish(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
        })
    }

    private fun finish(id: String?) {
        val cb = id?.let { doneCallbacks.remove(it) } ?: return
        main.post(cb)
    }

    /** Best offline voice for the language, if the phone has one. */
    private fun offlineVoice(lang: Lang): Voice? = runCatching {
        tts.voices
            ?.filter { it.locale.language == lang.locale.language && !it.isNetworkConnectionRequired }
            ?.sortedWith(
                compareByDescending<Voice> { it.locale.country == lang.locale.country }
                    .thenByDescending { it.quality }
            )
            ?.firstOrNull()
    }.getOrNull()

    fun hasOfflineVoice(lang: Lang): Boolean = ready && offlineVoice(lang) != null

    /** Speaks [text]; [onDone] runs on the main thread when finished (or immediately if TTS is unavailable). */
    fun speak(text: String, lang: Lang, onDone: () -> Unit = {}) {
        if (!ready || text.isBlank()) {
            main.post(onDone)
            return
        }
        val voice = offlineVoice(lang)
        if (voice != null) tts.voice = voice else tts.language = lang.locale
        tts.setSpeechRate(rate)
        val id = "u" + ids.incrementAndGet()
        doneCallbacks[id] = onDone
        val result = tts.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        if (result != TextToSpeech.SUCCESS) finish(id)
    }

    fun stop() {
        tts.stop()
        val pending = doneCallbacks.keys.toList()
        pending.forEach { finish(it) }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
