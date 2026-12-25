package de.nico.mail

import de.nico.mail.data.*
import de.nico.mail.domain.*
import de.nico.mail.ui.*

import android.Manifest
import android.os.Build
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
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
        // Immer dunkle Systemleisten, passend zum schwarzen Design
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        NewMailWorker.schedule(this, model.settings.notifications)
        setContent { MailTheme { App(model) } }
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
        Box(Modifier.fillMaxSize()) {
            Navigation(model)
            UndoBar(model, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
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

/** Seitenwechsel gleiten je nach Richtung; jede Seite behält ihren Zustand (z. B. Scrollposition). */
@Composable
private fun Navigation(model: AppModel) {
    val states = rememberSaveableStateHolder()
    AnimatedContent(
        model.stack.last(),
        transitionSpec = {
            val forward = targetState.id > initialState.id
            val dir = if (forward) 1 else -1
            ((slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { dir * it / if (forward) 1 else 4 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -dir * it / if (forward) 4 else 1 } + fadeOut(tween(220))))
                .apply { targetContentZIndex = if (forward) 1f else 0f }
        },
        contentKey = { it.id },
        label = "screen",
    ) { entry ->
        states.SaveableStateProvider(entry.id) {
            Surface(Modifier.fillMaxSize(), color = Black) {
                // Der Willkommen-Hintergrund reicht bis hinter die Systemleisten
                val insets = if (entry.screen == Screen.Welcome) Modifier else Modifier.safeDrawingPadding().imePadding()
                Box(insets) {
                when (val s = entry.screen) {
                    Screen.Welcome -> WelcomeScreen(model)
                    Screen.Setup -> SetupScreen(model)
                    Screen.Inbox -> InboxScreen(model)
                    is Screen.Read -> ReadScreen(model, s.mail)
                    is Screen.Compose -> ComposeScreen(model, s)
                    is Screen.FolderView -> FolderScreen(model, s.name)
                    is Screen.BoxView -> BoxScreen(model, s.box)
                    is Screen.FolderEdit -> FolderEditScreen(model, s.name)
                    Screen.Search -> SearchScreen(model)
                    Screen.Rules -> RulesScreen(model)
                    Screen.Insight -> InsightScreen(model)
                    is Screen.InsightList -> InsightListScreen(model, s.group)
                    is Screen.InsightMail -> InsightMailScreen(model, s.mail)
                    is Screen.RuleEdit -> RuleEditScreen(model, s.name)
                    Screen.Cleanup -> CleanupScreen(model)
                    Screen.Trusted -> TrustedScreen(model)
                    Screen.Stats -> StatsScreen(model)
                    Screen.Calendar -> CalendarScreen(model)
                    Screen.SettingsView -> SettingsScreen(model)
                }
                }
            }
        }
    }
}

@Composable
private fun UndoBar(model: AppModel, modifier: Modifier) {
    val undo = model.undo
    var label by remember { mutableStateOf("") }
    if (undo != null) label = undo.label
    AnimatedVisibility(undo != null, modifier.padding(16.dp, 0.dp, 16.dp, 84.dp), slideInVertically { it } + fadeIn(), slideOutVertically { it } + fadeOut()) {
        // Langsam wandernder Verlauf im Rahmen hebt die Leiste vom Hintergrund ab
        val shift by rememberInfiniteTransition(label = "rand").animateFloat(
            0f, 900f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "lauf",
        )
        val accent = if (label.endsWith(Mailbox.TRASH.label)) Red else Green
        val brush = Brush.linearGradient(
            listOf(accent, accent.copy(alpha = 0.15f), accent),
            start = Offset(shift, 0f), end = Offset(shift + 450f, 120f), tileMode = TileMode.Mirror,
        )
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape).background(androidx.compose.ui.graphics.Color(0xFF1C1C1C))
                .border(2.dp, brush, shape).padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), color = White)
            TextButton({ model.undoMove() }) { Text("Rückgängig", color = accent) }
        }
    }
}
