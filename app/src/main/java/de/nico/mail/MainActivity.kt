package de.nico.mail

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NewMailWorker.schedule(this, model.settings.notifications)
        setContent { MailTheme { App(model) } }
    }
}

/** Liefert eine Funktion, die sich bei Google anmeldet und synchronisiert. */
@Composable
fun rememberSync(model: AppModel): (Boolean) -> Unit {
    val context = LocalContext.current
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        val token = DriveSync.tokenFromResult(context as ComponentActivity, it.data)
        if (token != null) {
            model.setSync(true)
            model.sync(token)
        } else model.error = "Google-Anmeldung abgebrochen oder nicht eingerichtet"
    }
    return { quiet ->
        DriveSync.authorize(
            context,
            onToken = { model.setSync(true); model.sync(it, quiet) },
            onConsent = { if (!quiet) consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) },
            onError = { if (!quiet) model.error = it },
        )
    }
}

@Composable
fun App(model: AppModel) {
    val context = LocalContext.current
    val sync = rememberSync(model)
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(model.accounts.isNotEmpty()) {
        if (model.accounts.isNotEmpty() && model.settings.notifications && Build.VERSION.SDK_INT >= 33) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Beim Start und nach Änderungen still synchronisieren
    LaunchedEffect(model.folders, model.settings) {
        if (model.syncEnabled) sync(true)
    }
    LaunchedEffect(model.notice) {
        model.notice?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            model.notice = null
        }
    }
    Surface(Modifier.fillMaxSize(), color = Black) {
        BackHandler(model.canGoBack) { model.back() }
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            when (val s = model.screen) {
                Screen.Welcome -> WelcomeScreen(model)
                Screen.Setup -> SetupScreen(model)
                Screen.Inbox -> InboxScreen(model)
                is Screen.Read -> ReadScreen(model, s.mail)
                is Screen.Compose -> ComposeScreen(model, s)
                is Screen.FolderView -> FolderScreen(model, s.name)
                is Screen.BoxView -> BoxScreen(model, s.box)
                is Screen.FolderEdit -> FolderEditScreen(model, s.name)
                Screen.Search -> SearchScreen(model)
                Screen.Cleanup -> CleanupScreen(model)
                Screen.Calendar -> CalendarScreen(model)
                Screen.SettingsView -> SettingsScreen(model)
            }
        }
        if (model.assigning.isNotEmpty()) FolderPicker(model)
        model.error?.let { message ->
            AlertDialog(
                onDismissRequest = { model.error = null },
                title = { Text("Das hat nicht geklappt") },
                text = { Text(message) },
                confirmButton = { TextButton({ model.error = null }) { Text("OK") } },
            )
        }
    }
}

@Composable
private fun FolderPicker(model: AppModel) = AlertDialog(
    onDismissRequest = { model.assigning = emptyList() },
    title = { Text("In Ordner") },
    text = {
        androidx.compose.foundation.layout.Column(Modifier.verticalScrollable()) {
            model.folders.forEach { f -> TextButton({ model.assign(f.name) }) { Text(f.name) } }
            if (model.folders.isEmpty()) Text("Noch keine virtuellen Ordner.")
        }
    },
    confirmButton = {
        TextButton({
            model.assigning = emptyList()
            model.go(Screen.FolderEdit(null))
        }) { Text("Neuer Ordner") }
    },
    dismissButton = { TextButton({ model.assigning = emptyList() }) { Text("Abbrechen") } },
)
