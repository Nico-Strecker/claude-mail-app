package de.nico.mail.email.infrastructure

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import de.nico.mail.App
import de.nico.mail.email.domain.Attachment
import de.nico.mail.email.domain.OutFile
import de.nico.mail.shared.safeName

const val MAX_ATTACHMENTS = 20_000_000

fun readFile(context: Context, uri: Uri, inline: Boolean): OutFile {
    var name = "datei"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) name = it.getString(0) ?: name
    }
    val out = ByteArrayOutputStream()
    context.contentResolver.openInputStream(uri)!!.use { input ->
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_ATTACHMENTS) { "Datei ist größer als 20 MB" }
        }
    }
    return OutFile(safeName(name), context.contentResolver.getType(uri) ?: "application/octet-stream", out.toByteArray(), inline)
}

/** Öffnet einen Anhang über den FileProvider; die Datei liegt nur im Cache der App. */
fun openAttachment(context: Context, attachment: Attachment, bytes: ByteArray) {
    val dir = File(context.cacheDir, "attachments").apply { deleteRecursively(); mkdirs() }
    val file = File(dir, safeName(attachment.name)).apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: attachment.type
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, attachment.name))
}

fun saveToDownloads(context: Context, name: String, type: String, bytes: ByteArray) =
    saveToDownloads(context, name, type) { it.write(bytes) }

/** [write] darf auch sehr große Inhalte Stück für Stück liefern. Bricht es ab, bleibt keine halbe Datei liegen. */
fun saveToDownloads(context: Context, name: String, type: String, write: (java.io.OutputStream) -> Unit) {
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val values = android.content.ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName(name))
            put(MediaStore.Downloads.MIME_TYPE, type)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Speichern nicht möglich")
        try {
            context.contentResolver.openOutputStream(uri)!!.buffered().use(write)
        } catch (e: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
    } else {
        val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: error("Kein Speicher")
        val file = File(dir, safeName(name))
        try {
            file.outputStream().buffered().use(write)
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
    }
}
