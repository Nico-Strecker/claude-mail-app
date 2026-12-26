package de.nico.mail.email.domain

object Unsubscribe {
    fun https(header: String?) = header?.let { Regex("<(https://[^>\\s]+)>").find(it)?.groupValues?.get(1) }
    fun mailto(header: String?) = header?.let { Regex("<mailto:([^>?\\s]+)").find(it)?.groupValues?.get(1) }
}
