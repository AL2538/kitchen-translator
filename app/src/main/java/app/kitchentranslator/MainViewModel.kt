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
import app.kitchentranslator.speech.AndroidSpeechEngine
import app.kitchentranslator.speech.EngineType
import app.kitchentranslator.speech.SpeechEngine
import app.kitchentranslator.speech.SpeechListener
import app.kitchentranslator.speech.VoskModel
import app.kitchentranslator.speech.VoskModelStore
import app.kitchentranslator.speech.VoskSpeechEngine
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
    val speaker = Speaker(app) { ttsReady = speakerReadyCheck() }
    private val pixelEngine = AndroidSpeechEngine(app)
    private val voskLazy = lazy { VoskSpeechEngine(app) }
    private val voskEngine by voskLazy
    private val engine: SpeechEngine get() = if (engineType == EngineType.PIXEL) pixelEngine else voskEngine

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

    private fun speakerReadyCheck() = speaker.ready

    // ---- Listening ----

    fun toggle(lang: Lang) {
        if (listeningLang == lang) {
            stopListening()
            return
        }
        if (listeningLang != null) engine.stop()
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
        clearPartial()
        status = "Stopped. Tap a button to listen again."
    }

    private fun clearPartial() {
        partial = ""
        partialTranslation = ""
        partialFlow.value = null
    }

    private fun listenerFor(lang: Lang) = object : SpeechListener {
        override fun onPartial(text: String) {
            if (listeningLang != lang) return
            partial = text
            partialFlow.value = lang to text
        }

        override fun onFinal(text: String) {
            if (listeningLang == lang) clearPartial()
            addEntry(lang, text)
        }

        override fun onStatus(message: String) {
            if (listeningLang == lang) status = message
        }

        override fun onError(message: String, fatal: Boolean) {
            status = message
            if (fatal && listeningLang == lang) {
                listeningLang = null
                clearPartial()
            }
        }
    }

    // ---- Conversation ----

    private fun addEntry(from: Lang, text: String) {
        val id = nextId++
        entries.add(Entry(id, from, text.replaceFirstChar { it.uppercase() }, null))
        viewModelScope.launch {
            val result = runCatching { translator.translate(text, from) }
            val idx = entries.indexOfFirst { it.id == id }
            if (idx < 0) return@launch
            result.onSuccess { translated ->
                entries[idx] = entries[idx].copy(translation = translated)
                if (autoSpeak) speak(translated, from.other)
            }.onFailure {
                entries[idx] = entries[idx].copy(
                    translation = "Translation not available — download the translation pack in Setup.",
                    failed = true,
                )
            }
        }
    }

    fun translateTyped(text: String, from: Lang) {
        if (text.isNotBlank()) addEntry(from, text.trim())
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

    fun clearConversation() = entries.clear()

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
        if (!on) speaker.stop()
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
