package de.nico.mail.thread.data

import de.nico.mail.App
import de.nico.mail.core.model.Mail


/** Eine Mail als Datei, die auch außerhalb der App nichts nachlädt und nichts ausführt. */
object Export {
    fun fileName(subject: String, date: Long, extension: String): String {
        val day = java.time.Instant.ofEpochMilli(date).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val name = subject.replace(Regex("[^\\p{L}\\p{N} ._-]+"), " ").replace(Regex("\\s+"), " ").trim().take(60).trim(' ', '.')
        return "$day ${name.ifEmpty { "Mail" }}.$extension"
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /**
     * Die Richtlinie verbietet Skripte, Formulare und jedes Nachladen (auch Zählpixel). Weiterleitungen
     * über meta oder base im Mailtext werden zusätzlich unschädlich gemacht.
     */
    fun html(subject: String, from: String, address: String, date: String, html: String?, text: String): String {
        val body = html?.replace(Regex("(?i)<(meta|base)"), "<x-$1")
            ?: "<pre style=\"white-space:pre-wrap;font-family:sans-serif\">${escape(text)}</pre>"
        return "<!doctype html><html><head>" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'; form-action 'none'\">" +
            "<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<title>${escape(subject)}</title></head><body style=\"background:#fff;color:#111\">" +
            "<div style=\"font-family:sans-serif;border-bottom:1px solid #ccc;padding-bottom:8px;margin-bottom:12px\">" +
            "<h2 style=\"margin:0 0 6px\">${escape(subject)}</h2>${escape(from)} &lt;${escape(address)}&gt;<br>${escape(date)}</div>" +
            body + "</body></html>"
    }
}
