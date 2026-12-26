package de.nico.mail.shared

import de.nico.mail.email.domain.Mail

/** Breite, für die eine Mail gebaut ist, damit sie verkleinert statt abgeschnitten wird. */
object Layout {
    private val tag = Regex("(?i)<(table|td|div|img)\\b[^>]*>")
    private val width = Regex("(?i)(?<![\\w-])(?:min-)?width\\s*[:=]\\s*[\"']?\\s*(\\d{3,4})(?![\\d%.])")

    fun fixedWidth(html: String): Int? =
        tag.findAll(html).flatMap { width.findAll(it.value) }.mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 361..1000 }.maxOrNull()
}
