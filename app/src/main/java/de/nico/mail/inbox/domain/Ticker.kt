package de.nico.mail.inbox.domain

import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.TickerMode



data class Count(val name: String, val new: Int, val unread: Int, val mode: TickerMode)

data class Tick(val folder: String, val text: String)

object Ticker {
    fun counts(folders: List<Folder>, mails: List<Mail>, since: Long): List<Count> =
        folders.filter { it.ticker != TickerMode.NONE }.sortedBy { it.name.lowercase() }.map { f ->
            val hits = mails.filter(f::matches)
            Count(f.name, hits.count { it.date >= since }, hits.count { it.unread }, f.ticker)
        }

    /** Wechselt zwischen "neu" und "ungelesen", nur wenn die Zahl über null liegt. */
    fun ticks(counts: List<Count>): List<Tick> = counts.flatMap {
        listOfNotNull(
            if (it.new > 0 && it.mode != TickerMode.UNREAD) Tick(it.name, "${it.new} neu") else null,
            if (it.unread > 0 && it.mode != TickerMode.NEW) Tick(it.name, "${it.unread} ungelesen") else null,
        )
    }
}
