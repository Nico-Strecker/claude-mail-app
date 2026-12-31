package de.nico.mail.core.data

import de.nico.mail.ai.domain.Agent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import android.net.ConnectivityManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import de.nico.mail.core.domain.LogoSources
import de.nico.mail.core.domain.Safety
import de.nico.mail.core.model.Mail

/**
 * Absender-Logos direkt von der Webseite des Absenders (nur https). Gespeichert wird je Domain,
 * nicht je Mail; bei vertrauten Absendern wird zusätzlich die Startseite nach Symbolen durchsucht.
 */
object Logos {
    /** Höchstens 8 MB im Speicher; auf der Platte bleiben Logos 30 Tage, Fehlschläge 7 Tage. */
    private val memory = object : LruCache<String, ImageBitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }
    private val missing: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private const val DAY = 86_400_000L
    private const val FOLDER = "logos4"
    private const val LIMIT = 400_000
    private const val PAGE = ".seite"

    @Volatile private var agent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    /** Antworten der Server bei Fehlschlägen, für den Debug-Einblick. */
    private val answers = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun cached(domains: List<String>): ImageBitmap? = domains.firstNotNullOfOrNull { memory.get(it) }

    /** Erst die Absender-Domain, dann die übergeordnete (support.example.de -> example.de). */
    fun fetch(context: Context, domains: List<String>, deep: Boolean): ImageBitmap? =
        domains.firstNotNullOfOrNull { single(context, it, "") }
            ?: if (deep) domains.asReversed().firstNotNullOfOrNull { single(context, it, PAGE) } else null

    private fun single(context: Context, domain: String, way: String): ImageBitmap? {
        memory.get(domain)?.let { return it }
        val key = domain + way
        if (key in missing) return null
        // Mehrere Zeilen desselben Absenders laden nur einmal
        synchronized(locks.getOrPut(domain) { Any() }) {
            memory.get(domain)?.let { return it }
            if (key in missing) return null
            runCatching { agent = android.webkit.WebSettings.getDefaultUserAgent(context) }
            val dir = File(context.cacheDir, FOLDER).apply { mkdirs() }
            val file = File(dir, domain)
            // Eine leere Datei merkt sich "nichts gefunden" auch nach einem Neustart
            val none = File(dir, "$key.fehlt")
            val now = System.currentTimeMillis()
            val stored = if (file.exists()) file.readBytes() else null
            var bytes = stored
            if (stored == null || now - file.lastModified() > 30 * DAY) {
                if (none.exists() && now - none.lastModified() < 7 * DAY) {
                    if (stored == null) {
                        missing += key
                        return null
                    }
                } else {
                    val found = if (way == PAGE) fromPage(domain) else direct(domain)
                    val fresh = found?.first
                    if (found != null) File(dir, "$domain.quelle").writeText(found.second)
                    // Ohne Netz bleibt das alte Logo erhalten
                    if (fresh != null) file.writeBytes(fresh) else if (online(context)) none.writeText(report(domain))
                    bytes = fresh ?: stored
                }
            }
            val bitmap = bytes?.let { decode(it) }
            if (bitmap == null) missing += key else memory.put(domain, bitmap)
            return bitmap
        }
    }

    private fun direct(domain: String) = listOf(
        "https://$domain/apple-touch-icon.png", "https://www.$domain/apple-touch-icon.png",
        "https://$domain/favicon.svg", "https://www.$domain/favicon.svg",
        "https://$domain/favicon.ico", "https://www.$domain/favicon.ico",
    ).firstNotNullOfOrNull { image(it) }

    /** Das Symbol, das auch im Browser-Tab erscheint. */
    private fun fromPage(domain: String) = listOf("https://www.$domain/", "https://$domain/")
        .firstNotNullOfOrNull { page ->
            download(page, cut = true)?.let { (html, url) ->
                val links = LogoSources.links(String(html), url)
                if (links.isEmpty()) answers[page] = "Seite ohne verwendbares Symbol"
                links.firstNotNullOfOrNull { image(it) }
            }
        }

    private fun image(url: String): Pair<ByteArray, String>? {
        val bytes = download(url, cut = false)?.first ?: return null
        if (Safety.isRaster(bytes) && decode(bytes) != null) return bytes to url
        if (Safety.isSvg(bytes)) rasterize(bytes)?.let { return it to url }
        answers[url] = "keine brauchbare Bilddatei"
        return null
    }


    /** Zeichnet ein SVG einmal als PNG; gespeichert und angezeigt wird nur dieses Bild. */
    private fun rasterize(bytes: ByteArray): ByteArray? = runCatching {
        // Ohne Resolver lädt die Bibliothek nichts nach
        SVG.setInternalEntitiesEnabled(false)
        val svg = SVG.getFromInputStream(bytes.inputStream())
        if (svg.documentViewBox == null && svg.documentWidth > 0 && svg.documentHeight > 0) {
            svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
        }
        svg.documentWidth = 192f
        svg.documentHeight = 192f
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }.getOrNull()

    /** Woher das angezeigte Logo stammt (für den Debug-Einblick). */
    /** Größe des gespeicherten Logos in Bytes, 0 ohne Logo. */
    fun bytes(context: Context, domains: List<String>): Long =
        domains.map { File(File(context.cacheDir, FOLDER), it) }.firstOrNull { it.exists() }?.length() ?: 0

    fun source(context: Context, domains: List<String>): String? {
        val dir = File(context.cacheDir, FOLDER)
        val domain = domains.firstOrNull { File(dir, it).exists() } ?: return null
        return File(dir, "$domain.quelle").takeIf { it.exists() }?.readText() ?: "https://$domain (früher gespeichert)"
    }

    private fun report(domain: String) = answers.filterKeys { URL(it).host.removePrefix("www.") == domain }.entries
        .sortedBy { it.key }.take(8).joinToString("\n") { "${it.key.removePrefix("https://")}: ${it.value}" }

    /** Was die Server beim letzten erfolglosen Versuch geantwortet haben. */
    fun failure(context: Context, domains: List<String>): List<String> = domains.asReversed().flatMap { domain ->
        listOf(domain, domain + PAGE).flatMap { File(File(context.cacheDir, FOLDER), "$it.fehlt").takeIf { f -> f.exists() }?.readLines().orEmpty() }
    }.filter { it.isNotBlank() }.distinct().take(20)

    private fun online(context: Context) =
        context.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    /** Verkleinert beim Lesen auf höchstens rund 192 px. */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
        val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 192) }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    /**
     * Liefert Inhalt und endgültige Adresse; [cut] schneidet große Seiten ab statt sie zu verwerfen.
     * Weiterleitungen werden einzeln geprüft: nur https und nie ins eigene Netz.
     */
    private fun download(url: String, cut: Boolean): Pair<ByteArray, String>? =
        // Manche Server mögen die Browser-Kennung nicht, andere nur diese
        attempt(url, cut, agent) ?: if (answers[url].let { it != null && it != "UnknownHostException" && it != "Antwort 404" }) {
            attempt(url, cut, "MailApp/1.0 (Android)")
        } else null

    private fun attempt(url: String, cut: Boolean, identity: String): Pair<ByteArray, String>? = runCatching {
        var target = URL(url)
        repeat(5) {
            if (target.protocol != "https" || !java.net.InetAddress.getAllByName(target.host).all(Safety::isPublic)) {
                answers[url] = "Ziel nicht erlaubt (kein https oder keine öffentliche Adresse)"
                return@runCatching null
            }
            val c = target.openConnection() as HttpsURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 6000
            c.readTimeout = 6000
            c.setRequestProperty("User-Agent", identity)
                c.setRequestProperty("Accept", "image/avif,image/webp,image/png,image/svg+xml,image/*,text/html;q=0.9,*/*;q=0.8")
                c.setRequestProperty("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
            try {
                if (c.responseCode in 301..308) {
                    val next = c.getHeaderField("Location")
                    if (next == null) {
                        answers[url] = "Weiterleitung ohne Ziel"
                        return@runCatching null
                    }
                    target = URL(target, next)
                    return@repeat
                }
                if (c.responseCode != 200) {
                    answers[url] = "Antwort ${c.responseCode}"
                    return@runCatching null
                }
                val out = ByteArrayOutputStream()
                c.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (out.size() < LIMIT) {
                        val n = input.read(buffer)
                        if (n < 0) return@runCatching out.toByteArray() to target.toString()
                        out.write(buffer, 0, n)
                    }
                }
                if (!cut) answers[url] = "Datei zu groß"
                return@runCatching if (cut) out.toByteArray() to target.toString() else null
            } finally {
                c.disconnect()
            }
        }
        answers[url] = "zu viele Weiterleitungen"
        null
    }.onFailure { answers[url] = it.javaClass.simpleName }.getOrNull()
}
