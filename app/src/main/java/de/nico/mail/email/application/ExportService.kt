package de.nico.mail.email.application

import de.nico.mail.email.domain.Body
import de.nico.mail.email.domain.Export
import de.nico.mail.email.domain.Mail

/** Baut die eigenständigen Dateien für den Export. */
class ExportService {
    class Document(val name: String, val html: String)

    fun originalName(mail: Mail) = Export.fileName(mail.subject, mail.date, "eml")

    /** [trusted]: nur dann wird das HTML der Mail übernommen, sonst reiner Text. */
    fun document(mail: Mail, body: Body, trusted: Boolean, extension: String): Document {
        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.LONG, java.text.DateFormat.SHORT, java.util.Locale.GERMANY)
            .format(java.util.Date(mail.date))
        val text = body.text.ifEmpty { body.html?.replace(Regex("<[^>]*>"), " ") ?: "" }
        return Document(
            Export.fileName(mail.subject, mail.date, extension),
            Export.html(mail.subject, mail.from, mail.fromAddress, date, body.html.takeIf { trusted }, text),
        )
    }
}
