package de.nico.mail.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import de.nico.mail.settings.infrastructure.DriveSync
import de.nico.mail.ui.AppModel

/** Liefert eine Funktion, die sich bei Google anmeldet und synchronisiert. */
@Composable
fun rememberSync(model: AppModel): (Boolean) -> Unit {
    val context = LocalContext.current
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        val token = DriveSync.tokenFromResult(context as ComponentActivity, it.data)
        if (token != null) {
            model.setSync(true)
            model.sync(token)
        } else model.fail("Google-Anmeldung abgebrochen oder nicht eingerichtet")
    }
    return { quiet ->
        DriveSync.authorize(
            context,
            onToken = { model.setSync(true); model.sync(it, quiet) },
            onConsent = { if (!quiet) consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) },
            onError = { if (!quiet) model.fail(it) },
        )
    }
}
