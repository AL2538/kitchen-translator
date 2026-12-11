package app.kitchentranslator.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kitchentranslator.Lang
import app.kitchentranslator.MainViewModel
import app.kitchentranslator.speech.AndroidSpeechEngine.PackStatus
import app.kitchentranslator.speech.EngineType
import app.kitchentranslator.speech.VoskModel

@Composable
fun SetupScreen(vm: MainViewModel, micGranted: Boolean, requestMic: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshSetup() }

    fun open(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("One-time setup", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Do this once while connected to Wi-Fi. After that, everything works with no internet.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (vm.setupMessage.isNotBlank()) {
            Text(vm.setupMessage, color = MaterialTheme.colorScheme.error)
        }

        Step("1. Microphone", if (micGranted) "Allowed ✓" else "Not allowed yet") {
            if (!micGranted) Button(onClick = requestMic) { Text("Allow microphone") }
        }

        Step(
            "2. Translation pack (Spanish ⇄ English, ~30 MB)",
            when {
                vm.translationDownloading -> "Downloading…"
                vm.translationReady == true -> "Installed ✓"
                vm.translationReady == false -> "Not installed"
                else -> "Checking…"
            },
        ) {
            if (vm.translationDownloading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (vm.translationReady != true) Button(onClick = vm::downloadTranslation) { Text("Download") }
        }

        Step("3. Speech recognition engine", null) {
            EngineType.entries.forEach { type ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = vm.engineType == type, onClick = { vm.updateEngine(type) })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    RadioButton(selected = vm.engineType == type, onClick = { vm.updateEngine(type) })
                    Column {
                        Text(type.title, fontWeight = FontWeight.SemiBold)
                        Text(type.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (vm.engineType == EngineType.PIXEL) {
            Step("4. Offline speech packs (Pixel)", if (vm.pixelOnDeviceAvailable) null else "This phone has no on-device recognizer — use Vosk.") {
                Lang.entries.forEach { lang ->
                    val status = vm.pixelPackStatus[lang] ?: PackStatus.UNKNOWN
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${lang.flag} ${lang.label}: ${status.label}", Modifier.weight(1f))
                        if (status == PackStatus.AVAILABLE || status == PackStatus.UNKNOWN) {
                            OutlinedButton(onClick = { vm.downloadPixelPack(lang) }) { Text("Download") }
                        }
                    }
                }
                Text(
                    "If a pack won't download here: open the phone's Settings → System → Languages → Speech → On-device recognition, and add Spanish (US) and English (US).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = vm::refreshSetup) { Text("Refresh") }
            }
        } else {
            Step("4. Vosk speech models", null) {
                VoskModel.entries.forEach { model ->
                    val progress = vm.voskProgress[model]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${model.lang.flag} ${model.lang.label} (~${model.sizeMb} MB): " +
                                if (vm.voskInstalled[model] == true) "Installed ✓" else "Not installed",
                            Modifier.weight(1f),
                        )
                        if (vm.voskInstalled[model] != true && progress == null) {
                            OutlinedButton(onClick = { vm.downloadVosk(model) }) { Text("Download") }
                        }
                    }
                    if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        Step(
            "5. Offline voices (for speaking translations aloud)",
            if (!vm.ttsReady) "Text-to-speech is not ready"
            else Lang.entries.joinToString("   ") { "${it.flag} " + if (vm.hasOfflineVoice(it)) "✓" else "missing" },
        ) {
            Text(
                "If a voice is missing: tap below → Speech Services by Google (gear icon) → Install voice data → install English (US) and Spanish (US).",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open(Intent("com.android.settings.TTS_SETTINGS")) }) { Text("Voice settings") }
                OutlinedButton(onClick = { open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }) { Text("Install voices") }
            }
        }

        Step("When to speak the translation", null) {
            Text(
                "Words and translations always appear on screen right away. This only controls when the phone starts talking.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = !vm.speakOnlyOnStop, onClick = { vm.updateSpeakOnlyOnStop(false) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = !vm.speakOnlyOnStop, onClick = { vm.updateSpeakOnlyOnStop(false) })
                Text("After the speaker pauses for %.1f seconds".format(vm.pauseSeconds), fontWeight = FontWeight.SemiBold)
            }
            if (!vm.speakOnlyOnStop) {
                Slider(
                    value = vm.pauseSeconds,
                    onValueChange = { vm.updatePauseSeconds((it * 2).let(Math::round) / 2f) },
                    valueRange = 0.5f..6f,
                    steps = 10,
                )
                Text(
                    "Longer = people can stop to think without the phone talking over them. Shorter = faster replies.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = vm.speakOnlyOnStop, onClick = { vm.updateSpeakOnlyOnStop(true) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = vm.speakOnlyOnStop, onClick = { vm.updateSpeakOnlyOnStop(true) })
                Text("Only after I tap Stop", fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Turn the voice off completely with the 🔊 switch at the top of the Talk screen.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Step("Microphone: pick up soft or distant voices", null) {
            val m = vm.mic
            fun set(new: app.kitchentranslator.audio.MicSettings) {
                vm.updateMic(new)
                vm.applyMicNow()
            }
            Toggle(
                "Clean up the microphone",
                "Lets the app process the mic before recognition. Turn off only if recognition gets worse.",
                m.enhanced,
            ) { set(m.copy(enhanced = it)) }
            if (m.enhanced || vm.engineType == EngineType.VOSK) {
                Toggle("Noise reduction", "Uses the phone's built-in noise and echo cancelling.", m.noiseReduction) {
                    set(m.copy(noiseReduction = it))
                }
                Toggle("Rumble filter", "Removes low hum from hoods, fans, dish machines and coolers.", m.rumbleFilter) {
                    set(m.copy(rumbleFilter = it))
                }
                Toggle("Automatic volume", "Turns quiet or far-away voices up and loud ones down.", m.autoGain) {
                    set(m.copy(autoGain = it))
                }
                Text(
                    (if (m.autoGain) "Maximum boost" else "Fixed boost") + ": +${m.boostDb.toInt()} dB",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = m.boostDb,
                    onValueChange = { vm.updateMic(m.copy(boostDb = it)) },
                    onValueChangeFinished = vm::applyMicNow,
                    valueRange = 0f..36f,
                    steps = 11,
                )
                Text(
                    "Higher = hears quieter and farther voices, but also more background noise. Watch the green bar on the Talk screen: it should jump when someone speaks.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                "Tip: the main microphone is on the bottom edge of the Pixel. Point that end toward whoever is talking.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Step("Text size", null) {
            Slider(value = vm.textScale, onValueChange = vm::updateTextScale, valueRange = 0.8f..1.8f, steps = 4)
        }

        Step("Test it", null) {
            Text(
                "Turn on Airplane mode, go to Talk, and try both buttons. If it works in Airplane mode, it will work in the kitchen.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Step(title: String, status: String?, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (status != null) Text(status, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
