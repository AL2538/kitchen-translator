package app.kitchentranslator

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

enum class Lang(
    val tag: String,
    val label: String,
    val flag: String,
    val mlKit: String,
    val locale: Locale,
) {
    SPANISH("es-US", "Español", "🇲🇽", TranslateLanguage.SPANISH, Locale.forLanguageTag("es-US")),
    ENGLISH("en-US", "English", "🇺🇸", TranslateLanguage.ENGLISH, Locale.US);

    val other: Lang get() = if (this == SPANISH) ENGLISH else SPANISH
}
