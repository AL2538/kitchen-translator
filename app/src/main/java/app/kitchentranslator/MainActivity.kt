package app.kitchentranslator

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.kitchentranslator.ui.AppTheme
import app.kitchentranslator.ui.ConversationScreen
import app.kitchentranslator.ui.PhrasesScreen
import app.kitchentranslator.ui.SetupScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                App(vm)
            }
        }
    }

    fun keepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun App(vm: MainViewModel) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingLang by remember { mutableStateOf<Lang?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        val lang = pendingLang
        pendingLang = null
        if (granted && lang != null) vm.toggle(lang)
    }

    val listening = vm.listeningLang != null
    LaunchedEffect(listening) {
        (context as? MainActivity)?.keepScreenOn(listening)
    }

    // First launch: send people to Setup until the essentials are installed.
    LaunchedEffect(vm.translationReady) {
        if (vm.translationReady == false && vm.entries.isEmpty() && tab == 0) tab = 2
    }

    val onToggle: (Lang) -> Unit = { lang ->
        if (micGranted) vm.toggle(lang)
        else {
            pendingLang = lang
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("💬" to "Talk", "📋" to "Phrases", "⚙️" to "Setup").forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 20.sp) },
                        label = { Text(label) },
                    )
                }
            }
        }
    ) { padding ->
        val mod = Modifier.padding(padding)
        when (tab) {
            0 -> ConversationScreen(vm, onToggle, mod)
            1 -> PhrasesScreen(vm, mod)
            else -> SetupScreen(
                vm = vm,
                micGranted = micGranted,
                requestMic = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = mod,
            )
        }
    }
}
