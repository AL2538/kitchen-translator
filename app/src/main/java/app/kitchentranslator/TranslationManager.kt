package app.kitchentranslator

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

/** On-device translation with Google ML Kit. Works offline once the Spanish pack (~30 MB) is downloaded. */
class TranslationManager {
    private val esToEn: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.SPANISH)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
    )
    private val enToEs: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.SPANISH)
            .build()
    )

    private fun client(from: Lang) = if (from == Lang.SPANISH) esToEn else enToEs

    suspend fun translate(text: String, from: Lang): String = client(from).translate(text).await()

    suspend fun isReady(): Boolean {
        val downloaded = RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }.toSet()
        // English is built into ML Kit; only the Spanish pack needs downloading.
        return TranslateLanguage.SPANISH in downloaded
    }

    suspend fun download() {
        val any = DownloadConditions.Builder().build()
        esToEn.downloadModelIfNeeded(any).await()
        enToEs.downloadModelIfNeeded(any).await()
    }

    fun close() {
        esToEn.close()
        enToEs.close()
    }
}
