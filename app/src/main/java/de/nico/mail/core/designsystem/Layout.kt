package de.nico.mail.core.designsystem

import de.nico.mail.core.model.Mail

/** Wie eine Mail auf den schmalen Bildschirm passt. */
object Layout {
    private val tag = Regex("(?i)<(table|td|div|img)\\b[^>]*>")
    private val width = Regex("(?i)(?<![\\w-])(?:min-)?width\\s*[:=]\\s*[\"']?\\s*(\\d{3,4})(?![\\d%.])")

    // Outlook-Sonderfälle stehen in Kommentaren und gelten für uns nicht
    private val comment = Regex("(?s)<!--.*?-->")
    private val viewport = Regex("(?i)<meta[^>]+name\\s*=\\s*[\"']?viewport[^>]*>")
    private val mobileRules = Regex("(?i)@media[^{]*max-width")
    private val cell = Regex("(?i)<(table|td)\\b[^>]*>")

    /** [viewport] ist der Wert für die Breitenangabe, [html] die angepasste Mail. */
    data class Page(val viewport: String, val html: String)

    fun fixedWidth(html: String): Int? =
        tag.findAll(html.replace(comment, "")).flatMap { width.findAll(it.value) }.mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 361..1000 }.maxOrNull()

    /**
     * Mails mit eigenen Handy-Regeln bleiben bildschirmbreit, einzelne starre Tabellen darin werden
     * nachgiebig. Starr gebaute Mails werden als Ganzes verkleinert.
     */
    fun prepare(html: String, screen: Int): Page {
        // Die Angaben der Mail selbst würden unsere überstimmen und das Zoomen sperren
        val clean = html.replace(viewport, "")
        if (mobileRules.containsMatchIn(clean)) {
            val fluid = cell.replace(clean) { found ->
                width.replace(found.value) { w ->
                    val px = w.groupValues[1].toInt()
                    if (px <= screen) w.value else w.value.removeSuffix(w.groupValues[1]) + "100%"
                }.replace("100%px", "100%")
            }
            return Page("device-width", fluid)
        }
        val fixed = fixedWidth(clean)
        return Page(if (fixed != null && fixed + 24 > screen) (fixed + 24).toString() else "device-width", clean)
    }
}
