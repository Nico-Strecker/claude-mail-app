package de.nico.mail.insights.data

import de.nico.mail.core.domain.SpamMark
/** Das Gesammelte als ZIP; [missing]: wie viele Originale nicht mehr da waren. */
class SpamExport(val zip: ByteArray, val missing: Int)

/** Originale der von Hand eingestuften Mails und ein Bericht dazu. */
fun spamArchive(marks: List<SpamMark>, original: (SpamMark) -> ByteArray?): SpamExport {
    var missing = 0
    val bytes = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use { out ->
        val report = StringBuilder()
        marks.forEachIndexed { i, mark ->
            val raw = runCatching { original(mark) }.getOrNull()
            if (raw == null) missing++
            else {
                out.putNextEntry(java.util.zip.ZipEntry("${i + 1}.eml"))
                out.write(raw)
                out.closeEntry()
            }
            report.append("${i + 1}. ${mark.kind}\nVon: ${mark.address}\nBetreff: ${mark.subject}\n")
            report.append("Prüfung sah: ${mark.seen.joinToString("; ").ifEmpty { "nichts" }}\n")
            if (raw == null) report.append("(Original nicht mehr gefunden)\n")
            report.append('\n')
        }
        out.putNextEntry(java.util.zip.ZipEntry("bericht.txt"))
        out.write(report.toString().toByteArray())
        out.closeEntry()
    }
    return SpamExport(bytes.toByteArray(), missing)
}
