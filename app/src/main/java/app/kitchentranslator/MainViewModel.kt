package app.kitchentranslator

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kitchentranslator.audio.MicSettings
import app.kitchentranslator.speech.AndroidSpeechEngine
import app.kitchentranslator.speech.EngineType
import app.kitchentranslator.speech.SpeechEngine
import app.kitchentranslator.speech.SpeechListener
import app.kitchentranslator.speech.VoskModel
import app.kitchentranslator.speech.VoskModelStore
import app.kitchentranslator.speech.VoskSpeechEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class Entry(
    val id: Long,
    val from: Lang,
    val original: String,
    val translation: String?,
    val failed: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // ---- Settings ----
    var engineType by mutableStateOf(
        runCatching { EngineType.valueOf(prefs.getString("engine", null) ?: "") }.getOrDefault(EngineType.PIXEL)
    )
        private set
    var autoSpeak by mutableStateOf(prefs.getBoolean("autoSpeak", true))
        private set
    var textScale by mutableStateOf(prefs.getFloat("textScale", 1f))
        private set
    /** How long the speaker must stay quiet before their words are translated and spoken. */
    var pauseSeconds by mutableStateOf(prefs.getFloat("pauseSeconds", 2f))
        private set

    /** If true, translations are only spoken after Stop is tapped. */
    var speakOnlyOnStop by mutableStateOf(prefs.getBoolean("speakOnlyOnStop", false))
        private set
    var mic by mutableStateOf(
        MicSettings(
            enhanced = prefs.getBoolean("micEnhanced", true),
            noiseReduction = prefs.getBoolean("micNoise", true),
            rumbleFilter = prefs.getBoolean("micRumble", true),
            autoGain = prefs.getBoolean("micAgc", true),
            boostDb = prefs.getFloat("micBoost", 24f),
        )
    )
        private set

    /** Live microphone level 0..1 for the meter. */
    var micLevel by mutableStateOf(0f)
        private set

    // ---- Conversation state ----
    var listeningLang by mutableStateOf<Lang?>(null)
        private set
    var status by mutableStateOf("Tap a button below and start talking.")
        private set
    var partial by mutableStateOf("")
        private set
    var partialTranslation by mutableStateOf("")
        private set
    val entries = mutableStateListOf<Entry>()
    private var nextId = 1L

    // ---- Setup state ----
    var translationReady by mutableStateOf<Boolean?>(null)
        private set
    var translationDownloading by mutableStateOf(false)
        private set
    var setupMessage by mutableStateOf("")
        private set
    val pixelPackStatus = mutableStateMapOf<Lang, AndroidSpeechEngine.PackStatus>()
    val voskInstalled = mutableStateMapOf<VoskModel, Boolean>()
    val voskProgress = mutableStateMapOf<VoskModel, Float>()
    var ttsReady by mutableStateOf(false)
        private set

    private val translator = TranslationManager()
    val speaker: Speaker = Speaker(app) { ok -> ttsReady = ok }
    private val pixelEngine = AndroidSpeechEngine(app)
    private val voskLazy = lazy { VoskSpeechEngine(app) }
    private val voskEngine by voskLazy
    private val engine: SpeechEngine
        get() = (if (engineType == EngineType.PIXEL) pixelEngine else voskEngine).also { it.mic = mic }

    private val partialFlow = MutableStateFlow<Pair<Lang, String>?>(null)
    private var speakingCount = 0

    init {
        // Live translation of the sentence while it is still being spoken.
        viewModelScope.launch {
            partialFlow.collectLatest { item ->
                if (item == null) {
                    partialTranslation = ""
                    return@collectLatest
                }
                val t = runCatching { translator.translate(item.second, item.first) }.getOrNull()
                if (t != null && partial == item.second) partialTranslation = t
            }
        }
        refreshSetup()
    }

    // ---- Listening ----

    fun toggle(lang: Lang) {
        if (listeningLang == lang) {
            stopListening()
            return
        }
        if (listeningLang != null) engine.stop()
        speakQueued()
        startListening(lang)
    }

    private fun startListening(lang: Lang) {
        listeningLang = lang
        clearPartial()
        status = "Starting…"
        engine.start(lang, listenerFor(lang))
        if (speakingCount > 0) engine.setPaused(true)
    }

    fun stopListening() {
        engine.stop()
        listeningLang = null
        micLevel = 0f
        clearPartial()
        speakQueued()
        status = "Stopped. Tap a button to listen again."
    }

    private fun clearPartial() {
        partial = ""
        partialTranslation = ""
        partialFlow.value = null
    }

    // ---- When to speak ----
    // Text and translations appear immediately. Spoken translations wait in this queue until the
    // speaker has been quiet for [pauseSeconds] (or until Stop, if [speakOnlyOnStop]).

    private val speechQueue = mutableListOf<Long>() // entry ids, in order
    private var flushRequested = false
    private var speakTimer: Job? = null

    private fun restartSpeakTimer() {
        speakTimer?.cancel()
        speakTimer = null
        if (speakOnlyOnStop || speechQueue.isEmpty()) return
        speakTimer = viewModelScope.launch {
            delay((pauseSeconds * 1000).toLong())
            speakQueued()
        }
    }

    /** Speak everything waiting in the queue, as soon as its translations are ready. */
    private fun speakQueued() {
        speakTimer?.cancel()
        speakTimer = null
        if (speechQueue.isEmpty()) return
        flushRequested = true
        tryFlush()
    }

    private fun tryFlush() {
        if (!flushRequested) return
        val queued = speechQueue.mapNotNull { id -> entries.firstOrNull { it.id == id } }
        if (queued.any { it.translation == null }) return // still translating; called again when done
        flushRequested = false
        speechQueue.clear()
        queued.filter { !it.failed }.forEach { speak(it.translation!!, it.from.other) }
    }

    private fun listenerFor(lang: Lang) = object : SpeechListener {
        override fun onPartial(text: String) {
            if (listeningLang != lang || text == partial) return
            partial = text
            partialFlow.value = lang to text
            if (speakTimer != null) restartSpeakTimer() // still talking: wait longer
        }

        override fun onFinal(text: String) {
            if (listeningLang == lang) clearPartial()
            addEntry(lang, text, queueSpeech = true)
            restartSpeakTimer()
        }

        override fun onStatus(message: String) {
            if (listeningLang == lang) status = message
        }

        override fun onLevel(level: Float) {
            micLevel = if (listeningLang == lang) level else 0f
        }

        override fun onError(message: String, fatal: Boolean) {
            status = message
            if (fatal && listeningLang == lang) {
                listeningLang = null
                micLevel = 0f
                clearPartial()
                speakQueued()
            }
        }
    }

    // ---- Conversation ----

    private fun addEntry(from: Lang, text: String, queueSpeech: Boolean) {
        val id = nextId++
        entries.add(Entry(id, from, text.replaceFirstChar { it.uppercase() }, null))
        if (autoSpeak && queueSpeech) speechQueue.add(id)
        viewModelScope.launch {
            val result = runCatching { translator.translate(text, from) }
            val idx = entries.indexOfFirst { it.id == id }
            if (idx < 0) return@launch
            result.onSuccess { translated ->
                entries[idx] = entries[idx].copy(translation = translated)
                if (autoSpeak && !queueSpeech) speak(translated, from.other)
            }.onFailure {
                entries[idx] = entries[idx].copy(
                    translation = "Translation not available — download the translation pack in Setup.",
                    failed = true,
                )
            }
            tryFlush()
        }
    }

    fun translateTyped(text: String, from: Lang) {
        if (text.isNotBlank()) addEntry(from, text.trim(), queueSpeech = false)
    }

    /** Speaks text while muting the microphone, so the phone doesn't translate itself. */
    fun speak(text: String, lang: Lang) {
        speakingCount++
        if (speakingCount == 1 && listeningLang != null) engine.setPaused(true)
        speaker.speak(text, lang) {
            speakingCount = (speakingCount - 1).coerceAtLeast(0)
            if (speakingCount == 0 && listeningLang != null) engine.setPaused(false)
        }
    }

    fun stopSpeaking() = speaker.stop()

    fun clearConversation() {
        speechQueue.clear()
        flushRequested = false
        entries.clear()
    }

    // ---- Settings ----

    fun updateEngine(type: EngineType) {
        if (type == engineType) return
        val wasListening = listeningLang
        if (wasListening != null) stopListening()
        engineType = type
        prefs.edit().putString("engine", type.name).apply()
        if (wasListening != null) startListening(wasListening)
    }

    fun updateAutoSpeak(on: Boolean) {
        autoSpeak = on
        prefs.edit().putBoolean("autoSpeak", on).apply()
        if (!on) {
            speaker.stop()
            speechQueue.clear()
        }
    }

    fun updateMic(settings: MicSettings) {
        if (settings == mic) return
        mic = settings
        prefs.edit()
            .putBoolean("micEnhanced", settings.enhanced)
            .putBoolean("micNoise", settings.noiseReduction)
            .putBoolean("micRumble", settings.rumbleFilter)
            .putBoolean("micAgc", settings.autoGain)
            .putFloat("micBoost", settings.boostDb)
            .apply()
    }

    /** Restart listening so new mic settings take effect (call when the user finishes adjusting). */
    fun applyMicNow() {
        val lang = listeningLang ?: return
        engine.stop()
        startListening(lang)
    }

    fun updateSpeakOnlyOnStop(on: Boolean) {
        speakOnlyOnStop = on
        prefs.edit().putBoolean("speakOnlyOnStop", on).apply()
        if (!on) restartSpeakTimer() else { speakTimer?.cancel(); speakTimer = null }
    }

    fun updatePauseSeconds(seconds: Float) {
        pauseSeconds = seconds
        prefs.edit().putFloat("pauseSeconds", seconds).apply()
    }

    fun updateTextScale(scale: Float) {
        textScale = scale
        prefs.edit().putFloat("textScale", scale).apply()
    }

    // ---- Setup ----

    val pixelOnDeviceAvailable: Boolean get() = pixelEngine.onDeviceAvailable

    fun refreshSetup() {
        viewModelScope.launch {
            translationReady = runCatching { translator.isReady() }.getOrDefault(false)
        }
        Lang.entries.forEach { lang ->
            pixelEngine.checkPack(lang) { pixelPackStatus[lang] = it }
        }
        VoskModel.entries.forEach { voskInstalled[it] = VoskModelStore.isInstalled(getApplication(), it) }
        ttsReady = speaker.ready
    }

    fun downloadTranslation() {
        if (translationDownloading) return
        translationDownloading = true
        setupMessage = ""
        viewModelScope.launch {
            runCatching { translator.download() }
                .onFailure { setupMessage = "Translation download failed: ${it.message}. Check the internet connection and try again." }
            translationDownloading = false
            translationReady = runCatching { translator.isReady() }.getOrDefault(false)
        }
    }

    fun downloadPixelPack(lang: Lang) {
        pixelEngine.downloadPack(lang)
        pixelPackStatus[lang] = AndroidSpeechEngine.PackStatus.DOWNLOADING
        setupMessage = "Download of the ${lang.label} speech pack requested. It runs in the background; tap Refresh in a minute."
    }

    fun downloadVosk(model: VoskModel) {
        if (voskProgress.containsKey(model)) return
        voskProgress[model] = 0f
        viewModelScope.launch {
            runCatching {
                VoskModelStore.download(getApplication(), model) { p ->
                    viewModelScope.launch { if (voskProgress.containsKey(model)) voskProgress[model] = p }
                }
            }.onFailure { setupMessage = "Vosk download failed: ${it.message}" }
            voskProgress.remove(model)
            voskInstalled[model] = VoskModelStore.isInstalled(getApplication(), model)
        }
    }

    fun hasOfflineVoice(lang: Lang) = ttsReady && speaker.hasOfflineVoice(lang)

    override fun onCleared() {
        pixelEngine.release()
        if (voskLazy.isInitialized()) voskEngine.release()
        speaker.shutdown()
        translator.close()
    }
}
