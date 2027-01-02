package de.nico.mail

import de.nico.mail.insights.ui.MessagesScreen
import de.nico.mail.insights.ui.MessagesViewModel
import de.nico.mail.settings.ui.TrustedScreen
import de.nico.mail.settings.ui.TrustedViewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/*
 * Hier wird verdrahtet: jedes ViewModel bekommt über den Konstruktor nur, was sein Bildschirm braucht.
 * Die Bildschirme selbst kennen weder AppModel noch Speicher.
 */

@Composable
fun MessagesRoute(app: AppModel) {
    val model = viewModel { MessagesViewModel(app.problemsFlow, { app.unseen = false }, app::clearProblems) }
    val state by model.state.collectAsStateWithLifecycle()
    MessagesScreen(state, app::back, model::shown, model::clear)
}

@Composable
fun TrustedRoute(app: AppModel) {
    val model = viewModel { TrustedViewModel(app.settingsFlow, app.mailsFlow, app::saveSettings) { app.trust(it, false) } }
    val state by model.state.collectAsStateWithLifecycle()
    TrustedScreen(state, app::back, model::search, model::valid, model::put, model::remove)
}
