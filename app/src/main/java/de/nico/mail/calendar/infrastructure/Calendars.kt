package de.nico.mail.calendar.infrastructure

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import de.nico.mail.App
import de.nico.mail.calendar.domain.Event

object Calendars {
    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun upcoming(context: Context, days: Int = 60, limit: Int = 200): List<Event> {
        val now = System.currentTimeMillis()
        return range(context, now, now + days * 86_400_000L, limit)
    }

    fun range(context: Context, from: Long, to: Long, limit: Int = 200): List<Event> {
        if (!allowed(context)) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DISPLAY_COLOR,
        )
        val result = mutableListOf<Event>()
        context.contentResolver.query(uri, columns, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && result.size < limit) {
                result += Event(it.getLong(0), it.getString(1) ?: "(ohne Titel)", it.getLong(2), it.getLong(3), it.getInt(4) == 1, it.getString(5) ?: "", it.getString(6)?.trim() ?: "", it.getInt(7))
            }
        }
        // Derselbe Termin aus Google- und Gerätekalender nur einmal
        return result.distinctBy { Triple(it.title.trim().lowercase(), it.begin, it.end) }
    }

    /** Die Kalender-App zeigt den ausgefüllten Termin, gespeichert wird erst dort. */
    fun add(context: Context, title: String, description: String = "", begin: Long? = null, end: Long? = null, allDay: Boolean = false) {
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.Events.DESCRIPTION, description)
        if (begin != null) intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
        if (end != null) intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        if (allDay) intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        context.startActivity(intent)
    }

    fun open(context: Context, id: Long) {
        context.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)))
    }
}
