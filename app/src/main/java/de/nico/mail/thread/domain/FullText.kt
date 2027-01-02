package de.nico.mail.thread.domain

import java.io.File

/** Teilt beliebig langen Text in kleine, reine Anzeigeseiten. Im Speicher liegt immer nur ein Stück. */
object FullText {
    const val PAGE = 100_000

    /**
     * Alles aus der Mail ist entschärft: Skripte, Links und Bilder kann es auf den Seiten nicht geben.
     * Liefert die Seiten in ihrer Reihenfolge, immer mindestens eine.
     */
    fun pages(text: java.io.Reader, dir: File, dark: Boolean): List<File> {
        val colors = if (dark) "background:#121212;color:#e6e6e6" else "background:#fff;color:#222"
        val head = "<!doctype html><meta charset=\"utf-8\">" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'\">" +
            "<meta name=\"viewport\" content=\"width=device-width\">" +
            "<style>body{margin:12px;font:15px sans-serif;white-space:pre-wrap;overflow-wrap:anywhere;$colors}</style><body>"
        val pages = mutableListOf<File>()
        var out: java.io.Writer? = null
        var count = 0
        fun open() = File(dir, "${pages.size}.html").also { pages += it }.bufferedWriter().also { it.write(head); out = it }
        val chunk = CharArray(8 * 1024)
        try {
            while (true) {
                val n = text.read(chunk)
                if (n < 0) break
                for (i in 0 until n) {
                    val c = chunk[i]
                    val page = out ?: open()
                    when (c) {
                        '<' -> page.write("&lt;")
                        '>' -> page.write("&gt;")
                        '&' -> page.write("&amp;")
                        else -> page.write(c.code)
                    }
                    // Zeichenpaare (Emojis) nicht trennen
                    if (++count >= PAGE && !c.isHighSurrogate()) {
                        page.close()
                        out = null
                        count = 0
                    }
                }
            }
            if (pages.isEmpty()) open()
        } finally {
            out?.close()
        }
        return pages
    }
}
