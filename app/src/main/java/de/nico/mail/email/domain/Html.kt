package de.nico.mail.email.domain

object Html {
    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private val address = Regex("https?://(?:&amp;|[^\\s<>\\[\\]&])+")

    /** Macht Web-Adressen anklickbar; geöffnet wird erst nach der Rückfrage der App. */
    private fun linked(escaped: String) = address.replace(escaped) {
        val url = it.value.trimEnd('.', ',', ';', ':', '!', '?', ')')
        "<a href=\"$url\" style=\"color:#5f9a3c !important;text-decoration:underline\">$url</a>" + it.value.substring(url.length)
    }

    /** Text nach HTML; [images] ersetzt Marken wie [Bild: name] durch eingebettete cid-Bilder. */
    fun of(text: String, images: Map<String, String>, links: Boolean = false): String =
        images.entries.fold((if (links) linked(escape(text)) else escape(text)).replace("\n", "<br>")) { html, (name, cid) ->
            html.replace(escape("[Bild: $name]"), "<img src=\"cid:$cid\" style=\"max-width:100%\">")
        }
}
