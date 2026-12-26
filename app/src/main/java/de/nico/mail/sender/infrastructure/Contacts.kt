package de.nico.mail.sender.infrastructure

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import java.util.concurrent.ConcurrentHashMap

/** Fotos aus den Kontakten des Handys. Gelesen wird nur auf dem Gerät, nichts geht nach außen. */
object Contacts {
    private var photos: Map<String, Uri>? = null
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()

    fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun cached(address: String): Bitmap? = bitmaps[address.lowercase()]

    fun photo(context: Context, address: String): Bitmap? {
        if (!allowed(context)) return null
        val key = address.lowercase()
        bitmaps[key]?.let { return it }
        val uri = synchronized(this) { photos ?: load(context).also { photos = it } }[key] ?: return null
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?.also { bitmaps[key] = it }
    }

    /** Neu einlesen, etwa nach dem Einschalten. */
    fun reset() {
        synchronized(this) { photos = null }
        bitmaps.clear()
    }

    private fun load(context: Context): Map<String, Uri> = buildMap {
        context.contentResolver.query(Email.CONTENT_URI, arrayOf(Email.ADDRESS, Email.PHOTO_URI), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(0)?.trim()?.lowercase() ?: continue
                val photo = c.getString(1) ?: continue
                put(address, Uri.parse(photo))
            }
        }
    }
}
