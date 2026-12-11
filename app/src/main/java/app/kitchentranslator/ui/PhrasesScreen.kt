package app.kitchentranslator.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kitchentranslator.Lang
import app.kitchentranslator.MainViewModel
import app.kitchentranslator.PHRASE_CATEGORIES
import java.text.Normalizer

private fun String.plain() =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

@Composable
fun PhrasesScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    var category by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val scale = vm.textScale

    val phrases = if (query.isBlank()) {
        PHRASE_CATEGORIES[category].phrases
    } else {
        val q = query.plain()
        PHRASE_CATEGORIES.flatMap { it.phrases }.filter { q in it.en.plain() || q in it.es.plain() }
    }

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search phrases (English or Spanish)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        if (query.isBlank()) {
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PHRASE_CATEGORIES.forEachIndexed { i, c ->
                    FilterChip(
                        selected = category == i,
                        onClick = { category = i },
                        label = { Text("${c.emoji} ${c.title}") },
                    )
                }
            }
        }
        Text(
            "Tap a phrase to say it in Spanish.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        LazyColumn(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(phrases, key = { it.en + it.es }) { phrase ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.speak(phrase.es, Lang.SPANISH) }
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(phrase.es, fontSize = (20 * scale).sp, fontWeight = FontWeight.SemiBold, color = SpanishColor)
                            Text(phrase.en, fontSize = (15 * scale).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.speak(phrase.en, Lang.ENGLISH) }) { Text("🔊 EN") }
                    }
                }
            }
        }
    }
}
