package de.nico.mail.data

import de.nico.mail.domain.*
import de.nico.mail.MainActivity
import de.nico.mail.R

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import android.net.ConnectivityManager
import android.util.LruCache
import android.net.Uri
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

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

fun saveToDownloads(context: Context, name: String, type: String, bytes: ByteArray) {
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val values = android.content.ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName(name))
            put(MediaStore.Downloads.MIME_TYPE, type)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Speichern nicht möglich")
        context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
    } else {
        val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: error("Kein Speicher")
        File(dir, safeName(name)).writeBytes(bytes)
    }
}

data class Event(
    val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val calendar: String, val location: String = "",
)

/** Adresse an die Karten-App geben; erst beim Antippen verlässt sie die App. */
fun showRoute(context: Context, address: String) {
    val query = android.net.Uri.encode(address.take(200))
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=$query"))) }
        .onFailure {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")))
        }
}

object Calendars {
    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun upcoming(context: Context, days: Int = 60): List<Event> {
        if (!allowed(context)) return emptyList()
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now)
            ContentUris.appendId(it, now + days * 86_400_000L)
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.EVENT_LOCATION,
        )
        val result = mutableListOf<Event>()
        context.contentResolver.query(uri, columns, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && result.size < 200) {
                result += Event(it.getLong(0), it.getString(1) ?: "(ohne Titel)", it.getLong(2), it.getLong(3), it.getInt(4) == 1, it.getString(5) ?: "", it.getString(6)?.trim() ?: "")
            }
        }
        // Derselbe Termin aus Google- und Gerätekalender nur einmal
        return result.distinctBy { Triple(it.title.trim().lowercase(), it.begin, it.end) }
    }

    /** Die Kalender-App zeigt den ausgefüllten Termin, gespeichert wird erst dort. */
    fun add(context: Context, title: String, description: String = "", begin: Long? = null) {
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.Events.DESCRIPTION, description)
        if (begin != null) intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
        context.startActivity(intent)
    }

    fun open(context: Context, id: Long) {
        context.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)))
    }
}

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

/** Abmelden per One-Click (RFC 8058), nur über https und ohne Weiterleitungen. */
fun oneClickUnsubscribe(url: String) {
    val c = URL(url).openConnection() as HttpsURLConnection
    c.requestMethod = "POST"
    c.instanceFollowRedirects = false
    c.connectTimeout = 10000
    c.readTimeout = 10000
    c.doOutput = true
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    c.outputStream.use { it.write("List-Unsubscribe=One-Click".toByteArray()) }
    val code = c.responseCode
    c.disconnect()
    require(code in 200..399) { "Abmelden fehlgeschlagen (HTTP $code)" }
}

class NewMailWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val store = Store(applicationContext)
        val settings = store.settings()
        if (!settings.notifications) return Result.success()
        val since = store.notifiedUntil
        if (settings.spamCheck) {
            Blocklist.load(applicationContext)
            runCatching { Blocklist.update(applicationContext) }
        }
        val fresh = store.accounts().flatMap { a ->
            runCatching { MailClient.load(a, limit = 30) }.getOrDefault(emptyList())
        }.filter { it.unread && it.fromAddress.lowercase() !in settings.blocked }
            .let { unread ->
                val done = store.ruleDone
                val hits = Rules.hits(settings.rules, unread, done)
                val marked = hits.groupBy { it.account }.flatMap { (email, list) ->
                    val account = store.accounts().firstOrNull { it.email == email } ?: return@flatMap emptyList<Mail>()
                    runCatching { MailClient.setRead(account, Mailbox.INBOX, list.map { it.uid }, true, background = true); list }
                        .getOrDefault(emptyList())
                }
                if (marked.isNotEmpty()) store.ruleDone = done + marked.map { it.key }
                unread - marked.toSet()
            }.filter { it.date > since }
        if (fresh.isEmpty()) return Result.success()
        store.notifiedUntil = fresh.maxOf { it.date }
        // Nur für relevante Mails, nicht für Werbung; beim ersten Lauf still
        val relevant = fresh.filter { it.relevant }
            .filter { !settings.spamCheck || Spam.check(it, it.fromAddress.lowercase() in settings.trusted, Blocklist::contains).risk == Risk.NONE }.sortedByDescending { it.date }
        if (since == 0L || relevant.isEmpty()) return Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("mail", "Neue Mails", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val first = relevant.first()
        val title = if (relevant.size == 1) first.from else "${relevant.size} neue Mails"
        val text = if (relevant.size == 1) first.subject else relevant.joinToString { it.from }
        val public = NotificationCompat.Builder(applicationContext, "mail")
            .setSmallIcon(R.drawable.ic_notify).setContentTitle("Neue Mail").build()
        manager.notify(
            1,
            NotificationCompat.Builder(applicationContext, "mail").setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build(),
        )
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!enabled) {
                work.cancelUniqueWork("new-mail")
                return
            }
            val request = PeriodicWorkRequestBuilder<NewMailWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            work.enqueueUniquePeriodicWork("new-mail", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
