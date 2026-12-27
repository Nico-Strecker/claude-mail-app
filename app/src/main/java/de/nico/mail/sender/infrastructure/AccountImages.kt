package de.nico.mail.sender.infrastructure

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.security.MessageDigest

/** Selbst gewählte Kontobilder; bleiben nur auf diesem Gerät. */
object AccountImages {
    private fun file(context: Context, email: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(email.lowercase().toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "konten").apply { mkdirs() }, "$name.png")
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Bitmap>>()

    /** Eigene Logos für Absender nutzen denselben Speicher mit diesem Präfix. */
    fun sender(address: String) = "von:" + address.lowercase()

    fun load(context: Context, email: String): Bitmap? = cache.getOrPut(email.lowercase()) {
        java.util.Optional.ofNullable(file(context, email).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) })
    }.orElse(null)

    /** Größe des eigenen Bildes in Bytes, 0 ohne Bild. */
    fun bytes(context: Context, email: String): Long = file(context, email).length()

    fun remove(context: Context, email: String) {
        file(context, email).delete()
        cache.remove(email.lowercase())
    }

    /** Auf höchstens 256 px verkleinern und quadratisch zuschneiden. */
    fun save(context: Context, email: String, uri: Uri) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0) { "Das ist kein Bild" }
        val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 256) }
        val source = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Bild nicht lesbar")
        val side = minOf(source.width, source.height)
        val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, minOf(side, 256), minOf(side, 256), true)
        file(context, email).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cache.remove(email.lowercase())
    }
}
