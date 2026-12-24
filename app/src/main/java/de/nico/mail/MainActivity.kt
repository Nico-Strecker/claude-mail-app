package de.nico.mail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MailTheme {
                Surface(Modifier.fillMaxSize(), color = Black) {
                    BackHandler(model.screen != Screen.Inbox && model.screen != Screen.Welcome) {
                        model.screen = if (model.accounts.isEmpty()) Screen.Welcome else Screen.Inbox
                    }
                    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                        when (val s = model.screen) {
                            Screen.Welcome -> WelcomeScreen(model)
                            Screen.Setup -> SetupScreen(model)
                            Screen.Inbox -> InboxScreen(model)
                            is Screen.Read -> ReadScreen(model, s.mail)
                            is Screen.Compose -> ComposeScreen(model, s)
                            is Screen.FolderView -> FolderScreen(model, s.name)
                            Screen.SettingsView -> SettingsScreen(model)
                        }
                    }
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
        }
    }
}
