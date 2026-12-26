package de.nico.mail.insights.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.panel

/** Was schiefgelaufen ist, ohne die Arbeit zu unterbrechen. */
@Composable
fun MessagesScreen(model: AppModel) {
    androidx.compose.runtime.LaunchedEffect(model.problems) { model.unseen = false }
    Column(Modifier.fillMaxSize()) {
        Header("Meldungen", { model.back() }) {
            if (model.problems.isNotEmpty()) androidx.compose.material3.TextButton({ model.clearProblems(); model.back() }) { Text("Alle entfernen") }
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            items(model.problems.size) { i ->
                val problem = model.problems[i]
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).panel(14).padding(14.dp)) {
                    Text(android.text.format.DateFormat.format("dd.MM. HH:mm", problem.time).toString(), color = Grey, fontSize = 12.sp)
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(problem.text) }
                }
            }
            if (model.problems.isEmpty()) item { Text("Alles in Ordnung.", Modifier.padding(24.dp), color = Grey) }
        }
    }
}
