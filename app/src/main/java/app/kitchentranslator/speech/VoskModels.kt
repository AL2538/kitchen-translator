package app.kitchentranslator.speech

import android.content.Context
import app.kitchentranslator.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

enum class VoskModel(val lang: Lang, val dirName: String, val url: String, val sizeMb: Int) {
    SPANISH(Lang.SPANISH, "vosk-model-small-es-0.42", "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip", 39),
    ENGLISH(Lang.ENGLISH, "vosk-model-small-en-us-0.15", "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip", 40);

    companion object {
        fun forLang(lang: Lang) = entries.first { it.lang == lang }
    }
}

object VoskModelStore {
    private fun root(context: Context) = File(context.filesDir, "vosk")

    fun modelDir(context: Context, model: VoskModel) = File(root(context), model.dirName)

    fun isInstalled(context: Context, model: VoskModel) =
        File(modelDir(context, model), ".installed").exists()

    /** Downloads and unpacks a model. [progress] is 0..1, called from a background thread. */
    suspend fun download(context: Context, model: VoskModel, progress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val zip = File(context.cacheDir, "${model.dirName}.zip")
            val conn = URL(model.url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            try {
                if (conn.responseCode != 200) throw IOException("Server answered ${conn.responseCode}")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: (model.sizeMb * 1_000_000L)
                conn.inputStream.use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            progress((done.toFloat() / total).coerceAtMost(0.95f))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val root = root(context).apply { mkdirs() }
            val target = modelDir(context, model)
            target.deleteRecursively()
            ZipInputStream(zip.inputStream().buffered()).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    val out = File(root, entry.name)
                    if (!out.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
                        throw IOException("Bad zip entry ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zin.copyTo(it) }
                    }
                }
            }
            zip.delete()
            if (!target.isDirectory) throw IOException("Model folder missing after unzip")
            File(target, ".installed").writeText("ok")
            progress(1f)
        }
}
