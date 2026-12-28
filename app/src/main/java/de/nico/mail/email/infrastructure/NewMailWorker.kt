package de.nico.mail.email.infrastructure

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
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.folder.domain.Rules
import de.nico.mail.security.domain.Risk
import de.nico.mail.security.domain.Spam
import de.nico.mail.security.infrastructure.Blocklist
import de.nico.mail.settings.infrastructure.Store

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
            val now = System.currentTimeMillis()
            if (settings.spamCheck) {
                Blocklist.load(applicationContext)
                runCatching { Blocklist.update(applicationContext) }
            }
            val accounts = store.accounts()
            var failed = 0
            val fresh = accounts.flatMap { a ->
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
                }.filter { it.date > since }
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
            // Nur für relevante Mails, nicht für Werbung
            val relevant = fresh.filter { it.relevant }
                .filter { !settings.spamCheck || Spam.check(it, it.fromAddress.lowercase() in settings.trusted, listed = Blocklist::contains).risk == Risk.NONE }.sortedByDescending { it.date }
            if (relevant.isEmpty()) return
            store.lastCheckInfo = "${relevant.size} gemeldet"
            val first = relevant.first()
            val title = if (relevant.size == 1) first.from else "${relevant.size} neue Mails"
            val text = if (relevant.size == 1) first.subject else relevant.joinToString { it.from }
            post(applicationContext, title, text)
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

        private fun post(applicationContext: Context, title: String, text: String) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("mail", "Neue Mails", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val public = NotificationCompat.Builder(applicationContext, "mail")
                .setSmallIcon(R.drawable.ic_notify).setContentTitle("Neue Mail").build()
            manager.notify(
                1,
                NotificationCompat.Builder(applicationContext, "mail").setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build(),
            )
        }

        fun test(context: Context) = post(context, "Test", "So sieht eine Benachrichtigung über neue Mails aus.")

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
