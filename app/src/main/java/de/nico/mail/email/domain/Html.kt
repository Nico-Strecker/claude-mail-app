package de.nico.mail.email.domain

object Html {
    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Text nach HTML; [images] ersetzt Marken wie [Bild: name] durch eingebettete cid-Bilder. */
    fun of(text: String, images: Map<String, String>): String =
        images.entries.fold(escape(text).replace("\n", "<br>")) { html, (name, cid) ->
            html.replace(escape("[Bild: $name]"), "<img src=\"cid:$cid\" style=\"max-width:100%\">")
        }
}
