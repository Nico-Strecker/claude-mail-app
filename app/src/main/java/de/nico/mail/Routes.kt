package de.nico.mail

import de.nico.mail.accounts.ui.SetupScreen
import de.nico.mail.accounts.ui.SetupViewModel
import de.nico.mail.core.designsystem.rememberContactPhotos
import de.nico.mail.folders.ui.FolderEditScreen
import de.nico.mail.folders.ui.FolderEditViewModel
import de.nico.mail.folders.ui.RuleEditScreen
import de.nico.mail.folders.ui.RuleEditViewModel
import de.nico.mail.folders.ui.RulesScreen
import de.nico.mail.insights.ui.CleanupScreen
import de.nico.mail.insights.ui.CleanupViewModel
import de.nico.mail.insights.ui.SenderActions
import de.nico.mail.insights.ui.SenderScreen
import de.nico.mail.insights.ui.SenderViewModel
import de.nico.mail.insights.ui.StatsScreen
import de.nico.mail.insights.ui.StatsViewModel
import de.nico.mail.insights.ui.MessagesScreen
import de.nico.mail.insights.ui.MessagesViewModel
import de.nico.mail.settings.ui.TrustedScreen
import de.nico.mail.settings.ui.TrustedViewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/*
 * Hier wird verdrahtet: jedes ViewModel bekommt über den Konstruktor nur, was sein Bildschirm braucht.
 * Die Bildschirme selbst kennen weder AppModel noch Speicher.
 */

/** Sofort auf dem Haupt-Thread: Textfelder dürfen ihrem Zustand nicht hinterherhinken. */
@Composable
private fun <T> StateFlow<T>.collect(): State<T> = collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)

private fun AppModel.senderActions() = SenderActions(::checkUnsubscribe, ::unsubscribeSender, ::trashSender)

@Composable
fun SetupRoute(app: AppModel) {
    val model = viewModel { SetupViewModel(app.busyFlow, app.settingsFlow, app::addAccount) }
    val state by model.state.collect()
    val contacts = rememberContactPhotos({ app.saveSettings(app.settings.copy(contactPhotos = it)) }) {
        app.fail("Ohne Zugriff auf die Kontakte gibt es keine Kontaktfotos")
    }
    SetupScreen(state, model::edit, contacts, model::connect, app::back)
}

@Composable
fun StatsRoute(app: AppModel) {
    val model = viewModel { StatsViewModel(app.accountsFlow, app.accountFlow, app.visibleFlow, app.loadingOlderFlow, app.settingsFlow, app::quota) }
    val state by model.state.collect()
    StatsScreen(state, app::back, model::sort) { app.go(Screen.Sender(it)) }
}

@Composable
fun CleanupRoute(app: AppModel) {
    val model = viewModel { CleanupViewModel(app.visibleFlow, app.busyFlow, app.unsubscribableFlow, app.settingsFlow, app.senderActions()) }
    val state by model.state.collect()
    CleanupScreen(state, model.actions, app::back) { app.go(Screen.Sender(it)) }
}

@Composable
fun SenderRoute(app: AppModel, address: String) {
    val model = viewModel {
        SenderViewModel(address, app.visibleFlow, app.selectingFlow, app.busyFlow, app.hasOlderFlow, app.unsubscribableFlow, app.senderActions())
    }
    val state by model.state.collect()
    SenderScreen(state, address, model.actions, app, app::back, app::loadOlder)
}

@Composable
fun FolderEditRoute(app: AppModel, original: String?) {
    val model = viewModel { FolderEditViewModel(original, app.foldersFlow, app.visibleFlow, app::saveFolders) }
    val state by model.state.collect()
    FolderEditScreen(state, model::edit, model::save, model::delete, app::back, app::home)
}

@Composable
fun RulesRoute(app: AppModel) {
    val settings by app.settingsFlow.collect()
    RulesScreen(settings.rules, app::back) { app.go(Screen.RuleEdit(it)) }
}

@Composable
fun RuleEditRoute(app: AppModel, original: String?) {
    val model = viewModel { RuleEditViewModel(original, app.settingsFlow, app.visibleFlow, app::saveRules) }
    val state by model.state.collect()
    RuleEditScreen(state, model::edit, model::save, model::delete, app::back)
}

@Composable
fun MessagesRoute(app: AppModel) {
    val model = viewModel { MessagesViewModel(app.problemsFlow, { app.unseen = false }, app::clearProblems) }
    val state by model.state.collect()
    MessagesScreen(state, app::back, model::shown, model::clear)
}

@Composable
fun TrustedRoute(app: AppModel) {
    val model = viewModel { TrustedViewModel(app.settingsFlow, app.mailsFlow, app::saveSettings) { app.trust(it, false) } }
    val state by model.state.collect()
    TrustedScreen(state, app::back, model::search, model::valid, model::put, model::remove)
}
