package de.nico.mail.email.infrastructure

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.settings.infrastructure.Store
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.TimeUnit

/** Eine Mail aus einer Benachrichtigung: Konto, Ordner, UID. */
data class MailRef(val account: String, val box: Mailbox, val uid: Long) {
    val key get() = "$account/$box/$uid"

    fun put(intent: Intent): Intent = intent.putExtra("account", account).putExtra("box", box.name).putExtra("uid", uid)

    companion object {
        fun from(intent: Intent): MailRef? {
            val account = intent.getStringExtra("account") ?: return null
            val box = Mailbox.entries.firstOrNull { it.name == intent.getStringExtra("box") } ?: return null
            val uid = intent.getLongExtra("uid", 0)
            return if (uid > 0) MailRef(account, box, uid) else null
        }
    }
}

enum class MailAction { READ, TRASH }

/** Knöpfe der Benachrichtigung. Nicht exportiert: nur die eigenen PendingIntents erreichen ihn. */
class MailActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        dismiss(context, id)
        val action = MailAction.entries.firstOrNull { it.name == intent.action } ?: return
        val mail = MailRef.from(intent) ?: return
        // Die offene App zieht sofort nach, der Server, sobald es Netz gibt
        changes.tryEmit(mail to action)
        val data = Data.Builder().putString("account", mail.account).putString("box", mail.box.name)
            .putLong("uid", mail.uid).putString("action", action.name).build()
        WorkManager.getInstance(context).enqueue(
            OneTimeWorkRequestBuilder<MailActionWorker>().setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
        )
    }

    companion object {
        val changes = MutableSharedFlow<Pair<MailRef, MailAction>>(extraBufferCapacity = 32)

        /** Meldung entfernen, mit ihr die Zusammenfassung, wenn nichts anderes mehr darunter steht. */
        fun dismiss(context: Context, id: String) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val shown = manager.activeNotifications
            val group = shown.firstOrNull { it.tag == id && it.id == 10 }?.notification?.group
            manager.cancel(id, 10)
            if (group != null && shown.none { it.id == 10 && it.tag != id && it.notification.group == group }) manager.cancel(group, 11)
        }
    }
}

class MailActionWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val box = Mailbox.entries.firstOrNull { it.name == inputData.getString("box") } ?: return Result.failure()
        val uid = inputData.getLong("uid", 0)
        val account = Store(applicationContext).accounts().firstOrNull { it.email == inputData.getString("account") } ?: return Result.failure()
        return runCatching {
            MailClient.setRead(account, box, listOf(uid), true, background = true)
            if (inputData.getString("action") == MailAction.TRASH.name) MailClient.move(account, box, listOf(uid), Mailbox.TRASH)
        }.fold({ Result.success() }, { if (runAttemptCount < 5) Result.retry() else Result.failure() })
    }
}
