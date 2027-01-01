package de.nico.mail.email.domain

/** Baut aus beliebig langem Text eine reine Anzeigeseite, Stück für Stück. */
object FullText {
    private const val BLOCK = 100_000

    /**
     * Blöcke mit content-visibility: gezeichnet wird nur, was zu sehen ist. Alles aus der Mail
     * ist entschärft, Skripte, Links und Bilder kann es darin nicht geben.
     */
    fun page(text: java.io.Reader, out: java.io.Writer, dark: Boolean) {
        val colors = if (dark) "background:#121212;color:#e6e6e6" else "background:#fff;color:#222"
        out.write(
            "<!doctype html><meta charset=\"utf-8\">" +
                "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'\">" +
                "<meta name=\"viewport\" content=\"width=device-width\">" +
                "<style>body{margin:12px;font:15px sans-serif;$colors}" +
                "div{white-space:pre-wrap;overflow-wrap:anywhere;content-visibility:auto;contain-intrinsic-size:auto 30000px}</style>",
        )
        val chunk = CharArray(8 * 1024)
        var inBlock = 0
        while (true) {
            val n = text.read(chunk)
            if (n < 0) break
            for (i in 0 until n) {
                val c = chunk[i]
                if (inBlock == 0) out.write("<div>")
                when (c) {
                    '<' -> out.write("&lt;")
                    '>' -> out.write("&gt;")
                    '&' -> out.write("&amp;")
                    else -> out.write(c.code)
                }
                // Zeichenpaare (Emojis) nicht trennen
                if (++inBlock >= BLOCK && !c.isHighSurrogate()) {
                    out.write("</div>")
                    inBlock = 0
                }
            }
        }
        if (inBlock > 0) out.write("</div>")
        out.flush()
    }
}
