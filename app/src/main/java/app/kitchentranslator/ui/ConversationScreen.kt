package app.kitchentranslator.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kitchentranslator.Entry
import app.kitchentranslator.Lang
import app.kitchentranslator.MainViewModel

@Composable
fun ConversationScreen(vm: MainViewModel, onToggle: (Lang) -> Unit, modifier: Modifier = Modifier) {
    val scale = vm.textScale
    val listState = rememberLazyListState()
    val itemCount = vm.entries.size + if (vm.partial.isNotBlank()) 1 else 0

    LaunchedEffect(itemCount, vm.partial, vm.entries.lastOrNull()?.translation) {
        if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
    }

    Column(modifier.fillMaxSize()) {
        // Status bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                vm.status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (vm.listeningLang != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text("🔊", fontSize = 16.sp)
            Switch(checked = vm.autoSpeak, onCheckedChange = vm::updateAutoSpeak, modifier = Modifier.padding(start = 4.dp))
        }

        if (vm.listeningLang != null) {
            // Mic level meter: if the bar barely moves while someone talks, they're too quiet/far.
            LinearProgressIndicator(
                progress = { vm.micLevel },
                color = if (vm.micLevel > 0.85f) StopColor else MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(6.dp),
            )
        }

        // Conversation
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.entries.isEmpty() && vm.partial.isBlank()) {
                item { EmptyHint() }
            }
            items(vm.entries, key = { it.id }) { entry ->
                EntryCard(entry, scale) { entry.translation?.let { vm.speak(it, entry.from.other) } }
            }
            if (vm.partial.isNotBlank()) {
                item(key = "partial") {
                    PartialCard(vm.listeningLang ?: Lang.SPANISH, vm.partial, vm.partialTranslation, scale)
                }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }

        TypeBox(vm)

        // Big talk buttons
        Row(
            Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TalkButton(
                active = vm.listeningLang == Lang.SPANISH,
                title = "🇲🇽 Español",
                subtitle = "Toque y hable",
                stopText = "■ Parar",
                color = SpanishColor,
                modifier = Modifier.weight(1f),
            ) { onToggle(Lang.SPANISH) }
            TalkButton(
                active = vm.listeningLang == Lang.ENGLISH,
                title = "🇺🇸 English",
                subtitle = "Tap and talk",
                stopText = "■ Stop",
                color = EnglishColor,
                modifier = Modifier.weight(1f),
            ) { onToggle(Lang.ENGLISH) }
        }
        if (vm.entries.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = vm::stopSpeaking) { Text("Stop voice") }
                TextButton(onClick = vm::clearConversation) { Text("Clear conversation") }
            }
        }
    }
}

@Composable
private fun EmptyHint() {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("How to use", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap Español when the other person is going to talk, or English when you are. " +
                "It keeps listening — there is no time limit — and translates each sentence as soon as the speaker pauses. " +
                "Tap the same button again to stop.\n\n" +
                "Toque Español y hable normalmente. El teléfono sigue escuchando sin límite de tiempo.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryCard(entry: Entry, scale: Float, onReplay: () -> Unit) {
    val spanish = entry.from == Lang.SPANISH
    val color = if (spanish) SpanishColor else EnglishColor
    Box(Modifier.fillMaxWidth(), contentAlignment = if (spanish) Alignment.CenterStart else Alignment.CenterEnd) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clickable(onClick = onReplay),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "${entry.from.flag} ${entry.original}",
                    fontSize = (15 * scale).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${entry.from.other.flag} " + (entry.translation ?: "…"),
                    fontSize = (22 * scale).sp,
                    lineHeight = (28 * scale).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entry.failed) MaterialTheme.colorScheme.error else color,
                )
            }
        }
    }
}

@Composable
private fun PartialCard(lang: Lang, text: String, translation: String, scale: Float) {
    val color = if (lang == Lang.SPANISH) SpanishColor else EnglishColor
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("${lang.flag} $text", fontSize = (15 * scale).sp, fontStyle = FontStyle.Italic)
            if (translation.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${lang.other.flag} $translation",
                    fontSize = (20 * scale).sp,
                    fontStyle = FontStyle.Italic,
                    color = color.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun TypeBox(vm: MainViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text("Type to translate…") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = {
                vm.translateTyped(text, Lang.ENGLISH); text = ""
            }),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        FilledTonalButton(onClick = { vm.translateTyped(text, Lang.ENGLISH); text = "" }, enabled = text.isNotBlank()) {
            Text("EN→ES")
        }
        Spacer(Modifier.width(4.dp))
        FilledTonalButton(onClick = { vm.translateTyped(text, Lang.SPANISH); text = "" }, enabled = text.isNotBlank()) {
            Text("ES→EN")
        }
    }
}

@Composable
private fun TalkButton(
    active: Boolean,
    title: String,
    subtitle: String,
    stopText: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (active) StopColor else color),
        modifier = modifier.height(96.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(if (active) "🎤 $stopText" else subtitle, fontSize = 14.sp, color = Color.White)
        }
    }
}
