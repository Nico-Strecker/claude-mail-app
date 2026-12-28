package de.nico.mail.core.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.nico.mail.MainActivity
import de.nico.mail.R
import de.nico.mail.NewMailWorker
import de.nico.mail.core.model.Account
import de.nico.mail.core.storage.Store
import kotlin.concurrent.thread

/** Nur wenn „Sofort benachrichtigen“ an ist: je Konto eine offene Verbindung, die neue Mails sofort meldet. */
class PushService : Service() {
    private class Watcher(val account: Account) {
        @Volatile var running = true
        @Volatile var connection: AutoCloseable? = null
        lateinit var worker: Thread

        fun stop() {
            running = false
            worker.interrupt()
            // Schließen spricht noch mit dem Server, also nicht auf dem Hauptthread
            val open = connection
            thread { runCatching { open?.close() } }
        }
    }

    private var watchers = emptyList<Watcher>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val started = runCatching {
            ServiceCompat.startForeground(
                this, 2, waiting(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        }.isSuccess
        val store = Store(this)
        val settings = store.settings()
        if (!started || !settings.notifications || !settings.push) {
            stopSelf()
            return START_NOT_STICKY
        }
        val accounts = store.accounts()
        // Läuft schon alles, bleiben die Verbindungen stehen
        if (watchers.map { it.account } != accounts) {
            watchers.forEach { it.stop() }
            watchers = accounts.map(::watch)
        }
        return START_STICKY
    }

    private fun watch(account: Account): Watcher {
        val watcher = Watcher(account)
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mail:push")
        watcher.worker = thread(start = false) {
            var pause = FIRST_PAUSE
            while (watcher.running) {
                val since = System.currentTimeMillis()
                runCatching {
                    MailClient.watch(account, { watcher.connection = it }) {
                        // Das Handy bleibt wach, bis die Meldung draußen ist
                        awake.acquire(60_000)
                        try {
                            NewMailWorker.run(applicationContext)
                        } finally {
                            if (awake.isHeld) awake.release()
                        }
                    }
                }
                if (!watcher.running) break
                // Hielt die Verbindung lange, gleich neu; sonst immer seltener versuchen
                pause = if (System.currentTimeMillis() - since > 60_000) FIRST_PAUSE else (pause * 2).coerceAtMost(10 * 60_000L)
                try {
                    Thread.sleep(pause)
                } catch (e: InterruptedException) {
                    break
                }
            }
        }
        watcher.worker.start()
        return watcher
    }

    private fun waiting(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("push", "Wartet auf neue Mails", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "push").setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Wartet auf neue Mails").setContentIntent(open).setOngoing(true).build()
    }

    override fun onDestroy() {
        watchers.forEach { it.stop() }
        watchers = emptyList()
        super.onDestroy()
    }

    companion object {
        private const val FIRST_PAUSE = 15_000L

        /** Startet oder beendet die Verbindung passend zu den Einstellungen. */
        fun apply(context: Context, on: Boolean) {
            val intent = Intent(context, PushService::class.java)
            // Aus dem Hintergrund darf Android den Start verweigern; dann bleibt der Takt
            runCatching { if (on) ContextCompat.startForegroundService(context, intent) else context.stopService(intent) }
        }
    }
}

/** Nach Neustart des Handys oder Update wieder verbinden. */
class PushStarter : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val settings = Store(context).settings()
        if (settings.notifications && settings.push) PushService.apply(context, true)
    }
}
