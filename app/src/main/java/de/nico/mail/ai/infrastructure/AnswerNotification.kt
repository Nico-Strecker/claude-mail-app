package de.nico.mail.ai.infrastructure

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.nico.mail.MainActivity
import de.nico.mail.R

/** „Deine Antwort ist da“, falls man inzwischen woanders ist. Ohne Berechtigung passiert nichts. */
object AnswerNotification {
    const val EXTRA = "assistant"
    private const val CHANNEL = "ki"

    fun show(context: Context, question: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "KI-Antworten", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).putExtra(EXTRA, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val public = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle("Antwort ist da").build()
        runCatching {
            manager.notify(
                12,
                NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle("Antwort ist da").setContentText(question).setContentIntent(open).setAutoCancel(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build(),
            )
        }
    }
}
