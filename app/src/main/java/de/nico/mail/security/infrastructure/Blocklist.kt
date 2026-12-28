package de.nico.mail.security.infrastructure

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Phishing-Domains von github.com/phishdestroy/destroylist (MIT) sowie Betrugs- und Schadsoftware-Domains von
 * github.com/ShadowWhisperer/BlockLists (Unlicense). Alle drei dürfen frei genutzt werden. Die Listen werden
 * geladen und lokal abgeglichen; Absender verlassen das Gerät nie. Gespeichert werden nur sortierte Prüfsummen.
 */
object Blocklist {
    private val lists = listOf(
        "https://raw.githubusercontent.com/phishdestroy/destroylist/main/list.txt",
        "https://raw.githubusercontent.com/ShadowWhisperer/BlockLists/master/Lists/Scam",
        "https://raw.githubusercontent.com/ShadowWhisperer/BlockLists/master/Lists/Malware",
    )
    private const val MAX_BYTES = 30_000_000L

    @Volatile private var hashes = LongArray(0)

    private fun file(context: Context) = File(context.filesDir, "blocklist3.bin")

    /** Stand aus früheren Listen; gilt, bis die neuen geladen sind. */
    private fun old(context: Context) = File(context.filesDir, "blocklist2.bin")

    fun hash(domain: String): Long = domain.fold(-3750763034362895579L) { h, c -> (h xor c.code.toLong()) * 1099511628211L }

    fun contains(domain: String) = hashes.binarySearch(hash(domain)) >= 0

    fun load(context: Context) {
        runCatching {
            DataInputStream((file(context).takeIf { it.exists() } ?: old(context)).inputStream().buffered()).use { input ->
                hashes = LongArray(input.readInt()) { input.readLong() }
            }
        }
    }

    /** Höchstens einmal am Tag; gibt true zurück, wenn es eine neue Liste gibt. */
    @Synchronized
    fun update(context: Context): Boolean {
        val target = file(context)
        if (System.currentTimeMillis() - target.lastModified() < 86_400_000L) return false
        // Fällt eine Liste aus, bleibt der bisherige Stand
        val result = lists.flatMap { download(it) ?: return false }.toLongArray()
        result.sort()
        val temp = File(target.path + ".tmp")
        DataOutputStream(temp.outputStream().buffered()).use { out ->
            out.writeInt(result.size)
            result.forEach { out.writeLong(it) }
        }
        temp.renameTo(target)
        old(context).delete()
        File(context.filesDir, "blocklist.bin").delete()
        hashes = result
        return true
    }

    /** Null bei leerer oder abgeschnittener Antwort. */
    private fun download(url: String): List<Long>? {
        val c = URL(url).openConnection() as HttpsURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        try {
            require(c.responseCode == 200) { "Liste nicht erreichbar" }
            var read = 0L
            val result = c.inputStream.bufferedReader().useLines { lines ->
                lines.onEach { read += it.length; require(read < MAX_BYTES) }
                    .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { hash(it) }.toList()
            }
            return result.takeIf { it.size >= 1000 }
        } finally {
            c.disconnect()
        }
    }
}
