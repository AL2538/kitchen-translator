package app.kitchentranslator.speech

import app.kitchentranslator.Lang

/** Callbacks are always delivered on the main thread. */
interface SpeechListener {
    /** Words recognised so far in the sentence that is still being spoken. */
    fun onPartial(text: String)

    /** A finished sentence / phrase. */
    fun onFinal(text: String)

    fun onStatus(message: String)

    /** [fatal] = listening has stopped and the user has to do something. */
    fun onError(message: String, fatal: Boolean)

    /** Microphone input level, 0..1 (for the level meter). May be called often. */
    fun onLevel(level: Float) {}
}

/**
 * A speech recogniser that keeps listening until [stop] is called.
 * There is deliberately no time limit: if the underlying recogniser ends a session
 * on its own, the engine silently starts a new one.
 * All methods must be called on the main thread.
 */
interface SpeechEngine {
    /** Applied on the next [start]. */
    var mic: app.kitchentranslator.audio.MicSettings

    fun start(lang: Lang, listener: SpeechListener)
    fun stop()

    /** Temporarily stop hearing (e.g. while the phone itself is speaking). */
    fun setPaused(paused: Boolean)
    fun release()
}

enum class EngineType(val title: String, val description: String) {
    PIXEL(
        "Pixel built-in (recommended)",
        "Google's on-device speech recognition that runs on the Pixel's Tensor chip. Fastest and most accurate. Needs the offline Spanish and English speech packs (one-time download in Setup).",
    ),
    VOSK(
        "Vosk (backup)",
        "An independent offline engine. Use it if the Pixel engine has problems. Less accurate, but works on any phone. Needs a one-time ~40 MB download per language.",
    ),
}
