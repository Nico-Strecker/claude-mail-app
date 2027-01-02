package de.nico.mail


import de.nico.mail.core.network.MailActionReceiver
import de.nico.mail.core.network.MailRef
import de.nico.mail.ai.ui.AssistantScreen
import de.nico.mail.ai.ui.ChatScreen
import android.content.Intent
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
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import de.nico.mail.core.designsystem.AccountStyle
import de.nico.mail.core.designsystem.LocalAccountStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import de.nico.mail.accounts.ui.WelcomeScreen
import de.nico.mail.calendar.ui.CalendarScreen
import de.nico.mail.compose.ui.ComposeScreen
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.MailTheme
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.contactPhotos
import de.nico.mail.core.designsystem.verticalScrollable
import de.nico.mail.core.model.Mailbox
import de.nico.mail.folders.ui.FolderEditScreen
import de.nico.mail.folders.ui.RuleEditScreen
import de.nico.mail.folders.ui.RulesScreen
import de.nico.mail.inbox.ui.BoxScreen
import de.nico.mail.inbox.ui.FolderScreen
import de.nico.mail.inbox.ui.InboxScreen
import de.nico.mail.insights.ui.InsightListScreen
import de.nico.mail.insights.ui.InsightMailScreen
import de.nico.mail.insights.ui.InsightScreen
import de.nico.mail.search.ui.SearchScreen
import de.nico.mail.settings.ui.SettingsDetailScreen
import de.nico.mail.settings.ui.SettingsScreen
import de.nico.mail.thread.ui.ReadScreen
import de.nico.mail.NewMailWorker
import de.nico.mail.core.network.PushService
import de.nico.mail.AppModel
import de.nico.mail.Screen

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        de.nico.mail.core.storage.CrashLog.install(this)
        // Immer dunkle Systemleisten, passend zum schwarzen Design
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        NewMailWorker.schedule(this, model.settings.notifications)
        // Auch nach dem Hinzufügen von Konten: beim nächsten Start werden alle beobachtet
        if (model.settings.notifications && model.settings.push) PushService.apply(this, true)
        if (savedInstanceState == null) fromNotification(intent)
        setContent {
            val accent = model.settings.accent
            androidx.compose.runtime.SideEffect { de.nico.mail.core.designsystem.Accent = androidx.compose.ui.graphics.Color(accent) }
            MailTheme { App(model) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        fromNotification(intent)
    }

    // Die Activity ist exportiert: aus dem Intent zählt nur, welche Mail eines eigenen Kontos gemeint ist
    private fun fromNotification(intent: Intent) {
        if (intent.getBooleanExtra(de.nico.mail.ai.data.AnswerNotification.EXTRA, false)) {
            model.openAssistant()
            return
        }
        val mail = MailRef.from(intent) ?: return
        intent.getStringExtra("id")?.let { MailActionReceiver.dismiss(this, it) }
        model.openFromNotification(mail, intent.getBooleanExtra("reply", false))
    }

    override fun onStop() {
        super.onStop()
        model.flush()
        // Ab jetzt zählt der Takt: in 5 Minuten wieder
        if (model.settings.notifications) NewMailWorker.next(this)
    }

}

@Composable
fun App(model: AppModel) {
    val context = LocalContext.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(model.accounts.isNotEmpty()) {
        if (model.accounts.isNotEmpty() && model.settings.notifications && Build.VERSION.SDK_INT >= 33) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Beim Start und nach Änderungen still synchronisieren
    LaunchedEffect(model.folders, model.settings) {
        if (model.syncEnabled) model.sync(quiet = true)
    }
    LaunchedEffect(model.settings.contactPhotos) { contactPhotos = model.settings.contactPhotos }
    LaunchedEffect(model.notice) {
        model.notice?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            model.notice = null
        }
    }
    val accounts = AccountStyle(model.accounts.map { it.email }, model.settings.accountLooks, model.settings.logos, model.iconVersion)
    CompositionLocalProvider(LocalAccountStyle provides accounts) { Surface(Modifier.fillMaxSize(), color = Black) {
        BackHandler(model.canGoBack) { model.back() }
        Box(Modifier.fillMaxSize()) {
            Navigation(model)
            UndoBar(model, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
            Banner(model, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
        }
        if (model.assigning.isNotEmpty()) FolderPicker(model)
    } }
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
    // Jede Seite im Stapel hat eigene ViewModels; verlässt sie den Stapel, verschwinden sie
    val screens = viewModel<ScreenStores>()
    AnimatedContent(
        model.stack.last(),
        transitionSpec = {
            // E-Mail und Kalender sind zwei Seiten nebeneinander: sanft überblenden statt schieben
            val tabs = setOf(Screen.Inbox, Screen.Calendar)
            if (initialState.screen in tabs && targetState.screen in tabs) {
                val dir = if (targetState.screen == Screen.Calendar) 1 else -1
                return@AnimatedContent (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { dir * it / 9 } + fadeIn(tween(240, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -dir * it / 9 } + fadeOut(tween(140)))
            }
            val forward = targetState.id > initialState.id
            val dir = if (forward) 1 else -1
            ((slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { dir * it / if (forward) 1 else 4 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -dir * it / if (forward) 4 else 1 } + fadeOut(tween(220))))
                .apply { targetContentZIndex = if (forward) 1f else 0f }
        },
        contentKey = { it.id },
        label = "screen",
    ) { entry ->
        val owner = remember(entry.id) { screens.owner(entry.id) }
        DisposableEffect(entry.id) { onDispose { screens.keep(model.stack.map { it.id }.toSet()) } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { states.SaveableStateProvider(entry.id) {
            Surface(Modifier.fillMaxSize(), color = Black) {
                // Der Willkommen-Hintergrund reicht bis hinter die Systemleisten
                val insets = if (entry.screen == Screen.Welcome) Modifier else Modifier.safeDrawingPadding().imePadding()
                Box(insets) {
                when (val s = entry.screen) {
                    Screen.Welcome -> WelcomeScreen { model.go(Screen.Setup) }
                    Screen.Setup -> SetupRoute(model)
                    Screen.Inbox -> InboxScreen(model)
                    is Screen.Read -> ReadScreen(model, s.mail)
                    is Screen.Compose -> ComposeScreen(model, s)
                    is Screen.FolderView -> FolderScreen(model, s.name)
                    is Screen.BoxView -> BoxScreen(model, s.box)
                    is Screen.FolderEdit -> FolderEditScreen(model, s.name)
                    is Screen.Search -> SearchScreen(model, s.from)
                    Screen.Rules -> RulesScreen(model)
                    Screen.Insight -> InsightScreen(model)
                    is Screen.InsightList -> InsightListScreen(model, s.group)
                    is Screen.InsightMail -> InsightMailScreen(model, s.mail)
                    is Screen.RuleEdit -> RuleEditScreen(model, s.name)
                    Screen.Cleanup -> CleanupRoute(model)
                    is Screen.Sender -> SenderRoute(model, s.address)
                    Screen.Trusted -> TrustedRoute(model)
                    Screen.Stats -> StatsRoute(model)
                    Screen.Messages -> MessagesRoute(model)
                    Screen.Assistant -> AssistantScreen(model)
                    Screen.Chat -> ChatScreen(model)
                    Screen.Calendar -> CalendarScreen(model)
                    Screen.SettingsView -> SettingsScreen(model)
                    is Screen.SettingsDetail -> SettingsDetailScreen(model, s.page)
                }
                }
            }
        } }
    }
}

/** Hinweis nach einer eigenen Aktion: verschwindet von selbst, nichts ist blockiert. */
@Composable
private fun Banner(model: AppModel, modifier: Modifier) {
    val text = model.banner
    var shown by remember { mutableStateOf("") }
    if (text != null) shown = text
    LaunchedEffect(text) {
        if (text != null) {
            kotlinx.coroutines.delay(7000)
            model.banner = null
        }
    }
    AnimatedVisibility(text != null, modifier.padding(16.dp, 0.dp, 16.dp, 150.dp), slideInVertically { it } + fadeIn(), slideOutVertically { it } + fadeOut()) {
        val shape = RoundedCornerShape(16.dp)
        Row(
            Modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape).background(androidx.compose.ui.graphics.Color(0xFF1C1C1C))
                .border(1.dp, Red, shape).clickable { model.banner = null }.padding(horizontal = 16.dp, vertical = 12.dp),
        ) { Text(shown, color = White, maxLines = 4) }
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
