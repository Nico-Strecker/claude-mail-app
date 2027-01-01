package de.nico.mail

import de.nico.mail.core.network.MailAction
import de.nico.mail.core.network.MailActionReceiver
import de.nico.mail.core.network.MailRef
import de.nico.mail.folders.domain.AutoRead
import android.net.Uri
import de.nico.mail.MainActivity
import de.nico.mail.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import de.nico.mail.core.domain.Risk
import de.nico.mail.folders.domain.Rules
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.storage.Blocklist
import de.nico.mail.core.storage.Store
import de.nico.mail.core.model.notifyMode
import de.nico.mail.core.model.NotifyMode

class NewMailWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        // Takt und Sicherheitsnetz können zusammenfallen; nacheinander prüfen, sonst doppelt gemeldet
        run(applicationContext)
        if (Store(applicationContext).settings().notifications) {
            // Der Takt hängt sich selbst an; das Sicherheitsnetz stößt ihn nur an, falls er abgerissen ist
            val own = inputData.getBoolean(CHAINED, false)
            next(applicationContext, if (own) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "new-mail"
        private const val OTHER_EVERY = 10 * 60_000L
        private const val CHAIN = "new-mail-soon"
        private const val CHAINED = "chained"
        private val lock = Any()

        /** Einmal nachsehen und melden; auch von der Dauerverbindung aus. */
        fun run(context: Context) = synchronized(lock) { check(context.applicationContext) }

        private fun check(applicationContext: Context) {
            val store = Store(applicationContext)
            val settings = store.settings()
            if (!settings.notifications) return
            val since = store.notifiedUntil
            val written = store.recipients().keys
            val now = System.currentTimeMillis()
            if (settings.spamCheck) {
                Blocklist.load(applicationContext)
                runCatching { Blocklist.update(applicationContext) }
            }
            val accounts = store.accounts()
            var failed = 0
            val unread = accounts.flatMap { a ->
                runCatching { MailClient.load(a, limit = 30) }.getOrElse { failed++; emptyList() }
            }.filter { it.unread && it.fromAddress.lowercase() !in settings.blocked }
                .let { unread ->
                    val done = store.ruleDone
                    val hits = Rules.hits(settings.rules, unread, done)
                    val marked = hits.groupBy { it.account }.flatMap { (email, list) ->
                        val account = store.accounts().firstOrNull { it.email == email } ?: return@flatMap emptyList<Mail>()
                        runCatching {
                            MailClient.setRead(account, Mailbox.INBOX, list.map { it.uid }, true, background = true)
                            list.groupBy { Rules.target(settings.rules, it) }.forEach { (to, moving) ->
                                if (to != null) MailClient.move(account, Mailbox.INBOX, moving.map { it.uid }, to)
                            }
                            list
                        }.getOrDefault(emptyList())
                    }
                    if (marked.isNotEmpty()) store.ruleDone = done + marked.map { it.key }
                    unread - marked.toSet()
                }
            // Werbung und Verdächtiges werden nie einzeln gemeldet
            fun harmless(m: Mail) = !settings.spamCheck ||
                Spam.check(m, m.fromAddress.lowercase() in settings.trusted, written = m.fromAddress.lowercase() in written, listed = Blocklist::contains).risk == Risk.NONE
            val old = AutoRead.due(settings.autoRead, settings.autoReadExcept, unread, now)
            old.groupBy { it.account }.forEach { (email, list) ->
                val account = accounts.firstOrNull { it.email == email } ?: return@forEach
                runCatching { MailClient.setRead(account, Mailbox.INBOX, list.map { it.uid }, true, background = true) }
            }
            val heard = (unread - old.toSet()).filter(::harmless).filterNot { Rules.muted(settings.rules, it) }
                .groupBy { settings.notifyMode(if (Rules.relevant(settings.rules, it)) "" else it.category) }
            val important = heard[NotifyMode.NOW].orEmpty()
            reportOthers(applicationContext, store, heard[NotifyMode.BUNDLE].orEmpty(), now)
            val fresh = unread.filter { it.date > since }
            // Für die Anzeige in den Einstellungen, damit man sieht, ob Android die Prüfung überhaupt ausführt
            store.lastCheck = now
            store.lastCheckFailed = failed
            // Der erste Lauf merkt sich nur den Stand; auch dann, wenn gerade nichts Ungelesenes da ist,
            // sonst würde die erste wirklich neue Mail verschluckt
            if (since == 0L) {
                store.notifiedUntil = maxOf(now, fresh.maxOfOrNull { it.date } ?: 0)
                return
            }
            // Damit man in den Einstellungen sieht, warum nichts gemeldet wurde
            store.lastCheckInfo = if (fresh.isEmpty()) "nichts Neues" else "${fresh.size} neu, nichts davon gemeldet (Werbung oder verdächtig)"
            if (fresh.isEmpty()) return
            store.notifiedUntil = fresh.maxOf { it.date }
            val relevant = important.filter { it.date > since }
            if (relevant.isEmpty()) return
            store.lastCheckInfo = "${relevant.size} gemeldet"
            post(applicationContext, "mail", "Neue Mails", relevant.map(::note))
        }

        /** Gesammelte Kategorien kommen höchstens alle zehn Minuten. */
        private fun reportOthers(context: Context, store: Store, others: List<Mail>, now: Long) {
            // Beim ersten Mal nur den Stand merken, sonst käme alles Alte auf einmal
            if (store.otherUntil == 0L) {
                store.otherUntil = now
                return
            }
            val waiting = others.filter { it.date > store.otherUntil }
            if (waiting.isEmpty() || now - store.otherAt < OTHER_EVERY) return
            store.otherAt = now
            store.otherUntil = waiting.maxOf { it.date }
            post(context, "other", "Gesammelte Mails", waiting.map(::note))
        }

        private fun online() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /**
         * Android erlaubt wiederkehrende Aufgaben nur alle 15 Minuten. Kürzere Abstände entstehen,
         * indem jede Prüfung die nächste einplant. Im Standby darf Android sie trotzdem verschieben.
         */
        fun next(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
            val request = OneTimeWorkRequestBuilder<NewMailWorker>()
                .setInitialDelay(150, TimeUnit.SECONDS)
                .setInputData(Data.Builder().putBoolean(CHAINED, true).build())
                .setConstraints(online()).build()
            WorkManager.getInstance(context).enqueueUniqueWork(CHAIN, policy, request)
        }

        private data class Note(val id: String, val title: String, val text: String, val mail: MailRef? = null)

        private fun note(m: Mail) = Note(m.key, m.from, m.subject, MailRef(m.account, m.box, m.uid))

        // Die Adresse in data macht jeden PendingIntent je Mail und Knopf einmalig
        private fun openIntent(context: Context, n: Note, reply: Boolean): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).setData(Uri.fromParts("nicomail", n.id, if (reply) "reply" else "open"))
                .putExtra("id", n.id).putExtra("reply", reply)
            n.mail?.put(intent)
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun actionIntent(context: Context, n: Note, action: MailAction): PendingIntent {
            val intent = Intent(context, MailActionReceiver::class.java).setAction(action.name)
                .setData(Uri.fromParts("nicomail", n.id, action.name)).putExtra("id", n.id)
            n.mail?.put(intent)
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        // [locked]: am gesperrten Handy erst nach dem Entsperren. Android klappt dafür die Leiste zu,
        // deshalb nur dort, wo wirklich etwas passieren kann (nicht beim bloßen Gelesen-Markieren).
        private fun button(label: String, intent: PendingIntent, locked: Boolean = true) =
            NotificationCompat.Action.Builder(0, label, intent).setAuthenticationRequired(locked).build()

        /** Jede Mail ist eine eigene Meldung in einer Gruppe, die man wie bei Chats aufklappen kann. */
        private fun post(context: Context, channel: String, name: String, notes: List<Note>) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val public = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify).setContentTitle("Neue Mail").build()
            fun builder() = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notify)
                .setContentIntent(open).setAutoCancel(true).setGroup(channel)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                // Auf dem Sperrbildschirm ohne Absender und Betreff
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            // Älteste zuerst, damit die neueste oben steht; Android zeigt nur eine begrenzte Zahl je App
            notes.take(20).reversed().forEach {
                manager.notify(
                    it.id, 10,
                    builder().setContentTitle(it.title).setContentText(it.text).setContentIntent(openIntent(context, it, false))
                        .addAction(button("Antworten", openIntent(context, it, true)))
                        .addAction(button("Gelesen", actionIntent(context, it, MailAction.READ), locked = false))
                        .addAction(button("Löschen", actionIntent(context, it, MailAction.TRASH)))
                        .build(),
                )
            }
            val lines = NotificationCompat.InboxStyle()
            notes.take(6).forEach { lines.addLine("${it.title}: ${it.text}") }
            manager.notify(channel, 11, builder().setContentTitle(name).setStyle(lines.setSummaryText(name)).setGroupSummary(true).build())
        }

        fun test(context: Context) = post(
            context, "mail", "Neue Mails",
            listOf(Note("test-1", "Test", "So sieht eine neue Mail aus."), Note("test-2", "Noch ein Test", "Mehrere werden gruppiert.")),
        )

        fun schedule(context: Context, enabled: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!enabled) {
                work.cancelUniqueWork(PERIODIC)
                work.cancelUniqueWork(CHAIN)
                return
            }
            val request = PeriodicWorkRequestBuilder<NewMailWorker>(15, TimeUnit.MINUTES)
                .setConstraints(online()).build()
            work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
            next(context)
        }
    }
}
