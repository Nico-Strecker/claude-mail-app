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
        val store = Store(applicationContext)
        val settings = store.settings()
        if (!settings.notifications) return Result.success()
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
                    runCatching { MailClient.setRead(account, Mailbox.INBOX, list.map { it.uid }, true, background = true); list }
                        .getOrDefault(emptyList())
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
            return Result.success()
        }
        if (fresh.isEmpty()) return Result.success()
        store.notifiedUntil = fresh.maxOf { it.date }
        // Nur für relevante Mails, nicht für Werbung
        val relevant = fresh.filter { it.relevant }
            .filter { !settings.spamCheck || Spam.check(it, it.fromAddress.lowercase() in settings.trusted, Blocklist::contains).risk == Risk.NONE }.sortedByDescending { it.date }
        if (relevant.isEmpty()) return Result.success()
        val first = relevant.first()
        val title = if (relevant.size == 1) first.from else "${relevant.size} neue Mails"
        val text = if (relevant.size == 1) first.subject else relevant.joinToString { it.from }
        post(applicationContext, title, text)
        return Result.success()
    }

    companion object {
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
                work.cancelUniqueWork("new-mail")
                return
            }
            val request = PeriodicWorkRequestBuilder<NewMailWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            work.enqueueUniquePeriodicWork("new-mail", ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
