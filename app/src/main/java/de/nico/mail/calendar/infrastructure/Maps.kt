package de.nico.mail.calendar.infrastructure

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.nico.mail.App

/** Adresse an die Karten-App geben; erst beim Antippen verlässt sie die App. */
fun showRoute(context: Context, address: String) {
    val query = android.net.Uri.encode(address.take(200))
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=$query"))) }
        .onFailure {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")))
        }
}
