package de.nico.mail.core.network

import de.nico.mail.ai.domain.Draft
import de.nico.mail.core.domain.decodeEntities
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import com.sun.mail.imap.protocol.IMAPProtocol
import java.io.ByteArrayOutputStream
import java.util.Date
import java.util.Properties
import javax.activation.DataHandler
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder as ImapBox
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import javax.mail.search.AndTerm
import javax.mail.search.BodyTerm
import javax.mail.search.ComparisonTerm
import javax.mail.search.FlagTerm
import javax.mail.search.ReceivedDateTerm
import javax.mail.search.SearchTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.SubjectTerm
import javax.mail.util.ByteArrayDataSource
import de.nico.mail.App
import de.nico.mail.core.domain.Html
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.domain.Unsubscribe
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Attachment
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.OutFile
import de.nico.mail.core.model.Outgoing
import de.nico.mail.core.model.SearchQuery

/** IMAP/SMTP, immer verschlüsselt und mit Prüfung des Servernamens. */
object MailClient {
    /** Nur für Tests gegen einen lokalen Testserver; in der App immer leer. */
    internal var testProps: Map<String, String> = emptyMap()

    const val PAGE = 500
    private const val MAX_INLINE = 3_000_000
    /** Mehr Zeichen je Mail werden nicht geladen: Müll-Mails mit zig Megabyte Text sprengen sonst den Speicher. */
    const val MAX_TEXT = 300_000
    const val MAX_HTML = 1_500_000
    /** Ab dieser Größe ist ein Text nicht mehr normal. */
    const val HUGE_TEXT = 2_000_000
    const val PREVIEW_TEXT = 20_000

    private fun imapProps() = Properties().apply {
        put("mail.store.protocol", "imaps")
        put("mail.imaps.ssl.enable", "true")
        put("mail.imaps.ssl.checkserveridentity", "true")
        put("mail.imaps.connectiontimeout", "15000")
        put("mail.imaps.timeout", "30000")
        put("mail.imaps.writetimeout", "30000")
        // Große Teile in wenigen Abrufen statt in tausenden 16-KB-Stücken
        put("mail.imaps.fetchsize", "262144")
        put("mail.imaps.peek", "true")
        putAll(testProps)
    }

    /**
     * Die Bibliothek schaltet bei Gmail von selbst "UTF8=ACCEPT" ein und schickt Suchworte mit Umlauten dann in einer
     * Form, die Gmail mit "BAD Could not parse command" ablehnt. Ohne die Erweiterung sendet sie "CHARSET UTF-8".
     */
    private fun newStore(session: Session): IMAPStore = object : IMAPStore(session, javax.mail.URLName("imaps", null, -1, null, null, null), "imaps", true) {
        override fun newIMAPProtocol(host: String?, port: Int): IMAPProtocol =
            object : IMAPProtocol(name, host, port, this.session.properties, isSSL, this.logger) {
                override fun enable(cap: String) {
                    if (!cap.equals("UTF8=ACCEPT", true)) super.enable(cap)
                }
            }
    }

    /** Eigene Verbindungen für Laden, Suchen und Öffnen, damit nichts aufeinander wartet. */
    private enum class Lane { SYNC, BULK, USER, OPEN, SEARCH }

    private class Connection {
        val lock = java.util.concurrent.locks.ReentrantLock()
        var store: IMAPStore? = null
    }

    /** So lange wartet etwas Sichtbares auf eine belegte Verbindung, dann nimmt es eine eigene. */
    private const val BUSY_WAIT = 1L
    private val spare = java.util.concurrent.Semaphore(2)

    private fun connect(a: Account) = newStore(Session.getInstance(imapProps())).also {
        it.connect(a.imapHost, a.imapPort, a.email, a.password)
    }

    private val pool = java.util.concurrent.ConcurrentHashMap<Triple<Account, Lane, Int>, Connection>()

    /** Gesucht wird über mehrere Verbindungen gleichzeitig. */
    private const val SEARCH_LANES = 3
    private val turn = java.util.concurrent.atomic.AtomicInteger()

    /**
     * Verbindung wiederverwenden statt für jede Aktion neu anzumelden. Mit [urgent] (jemand schaut auf den
     * Ladebalken) blockiert eine lange oder hängende Aufgabe nicht: dann läuft es über eine eigene Verbindung.
     */
    private fun <T> withStore(a: Account, lane: Lane = Lane.USER, urgent: Boolean = false, block: (IMAPStore) -> T): T {
        val slot = if (lane == Lane.SEARCH) Math.floorMod(turn.getAndIncrement(), SEARCH_LANES) else 0
        val connection = pool.getOrPut(Triple(a, lane, slot)) { Connection() }
        if (!urgent) connection.lock.lock()
        else if (!connection.lock.tryLock(if (lane == Lane.OPEN) 0L else BUSY_WAIT, java.util.concurrent.TimeUnit.SECONDS)) {
            if (!spare.tryAcquire()) connection.lock.lock()
            else try {
                return connect(a).use(block)
            } finally {
                spare.release()
            }
        }
        try {
            // isConnected prüft mit NOOP, ob der Server die Verbindung noch hält
            val store = connection.store?.takeIf { it.isConnected } ?: connect(a).also { connection.store = it }
            try {
                return block(store)
            } catch (e: javax.mail.MessagingException) {
                runCatching { store.close() }
                connection.store = null
                throw e
            }
        } finally {
            connection.lock.unlock()
        }
    }

    /**
     * Hält eine eigene Verbindung zum Posteingang offen und meldet, sobald der Server etwas Neues schickt (IMAP IDLE).
     * Kehrt nur mit einer Ausnahme zurück, etwa wenn die Verbindung abreißt oder [open] sie schließt.
     */
    fun watch(a: Account, open: (AutoCloseable) -> Unit, changed: () -> Unit) {
        // Server beenden IDLE nach rund 29 Minuten; danach gilt die Verbindung als tot und wird neu aufgebaut
        val props = imapProps().apply { put("mail.imaps.timeout", (28 * 60_000).toString()) }
        val store = newStore(Session.getInstance(props))
        open(AutoCloseable { store.close() })
        store.use {
            it.connect(a.imapHost, a.imapPort, a.email, a.password)
            val inbox = it.getFolder("INBOX") as IMAPFolder
            inbox.open(ImapBox.READ_ONLY)
            var arrived = true
            inbox.addMessageCountListener(object : javax.mail.event.MessageCountAdapter() {
                override fun messagesAdded(e: javax.mail.event.MessageCountEvent) {
                    arrived = true
                }
            })
            while (true) {
                // Beim ersten Mal auch ohne Meldung prüfen: in der Lücke davor kann etwas gekommen sein
                if (arrived) {
                    arrived = false
                    changed()
                }
                inbox.idle(true)
            }
        }
    }

    fun disconnect() {
        pool.values.forEach { c -> runCatching { c.store?.close() } }
        pool.clear()
    }

    private val attributes = mapOf(
        Mailbox.DRAFTS to "\\Drafts", Mailbox.SENT to "\\Sent", Mailbox.ARCHIVE to "\\Archive",
        Mailbox.TRASH to "\\Trash", Mailbox.SPAM to "\\Junk",
    )
    private val names = mapOf(
        Mailbox.DRAFTS to listOf("drafts", "entwürfe", "entwurf"),
        Mailbox.SENT to listOf("sent", "gesendet", "sent items", "sent messages"),
        Mailbox.ARCHIVE to listOf("archive", "archiv", "all mail", "alle nachrichten"),
        Mailbox.TRASH to listOf("trash", "papierkorb", "gelöscht", "deleted", "deleted items"),
        Mailbox.SPAM to listOf("spam", "junk", "spamverdacht", "junk e-mail"),
    )

    private fun find(store: IMAPStore, box: Mailbox): IMAPFolder? {
        if (box == Mailbox.INBOX) return store.getFolder("INBOX") as IMAPFolder
        val all = store.defaultFolder.list("*").map { it as IMAPFolder }
        fun attr(name: String) = all.firstOrNull { f -> f.attributes.any { it.equals(name, true) } }
        return attr(attributes.getValue(box))
            ?: (if (box == Mailbox.ARCHIVE) attr("\\All") else null)
            ?: all.firstOrNull { it.name.lowercase() in names.getValue(box) }
    }

    private fun <T> withBox(a: Account, box: Mailbox, lane: Boolean = false, urgent: Boolean = false, block: (IMAPStore, IMAPFolder) -> T): T = withStore(a, if (lane) Lane.SYNC else Lane.USER, urgent) { store ->
        inFolder(store, box) { block(store, it) }
    }

    private fun <T> inFolder(store: IMAPStore, box: Mailbox, block: (IMAPFolder) -> T): T {
        val folder = find(store, box) ?: error("Ordner „${box.label}“ gibt es auf dem Server nicht")
        folder.open(ImapBox.READ_WRITE)
        return try {
            block(folder)
        } finally {
            // false: nie nebenbei als gelöscht markierte Mails endgültig entfernen
            runCatching { folder.close(false) }
        }
    }

    fun check(a: Account) = withBox(a, Mailbox.INBOX) { _, _ -> }

    private fun profile() = FetchProfile().apply {
        add(FetchProfile.Item.ENVELOPE)
        add(FetchProfile.Item.FLAGS)
        add(FetchProfile.Item.CONTENT_INFO)
        add(UIDFolder.FetchProfileItem.UID)
        add("List-Unsubscribe")
        add("Precedence")
        add("Authentication-Results")
        add("X-Spam-Flag")
        add("X-Spam-Status")
    }

    private fun attachmentNames(p: Part, depth: Int = 0): List<String> = runCatching {
        when {
            depth > 6 -> emptyList()
            p.isMimeType("multipart/*") && !Part.ATTACHMENT.equals(p.disposition, true) ->
                (p.content as Multipart).let { mp -> (0 until mp.count).flatMap { attachmentNames(mp.getBodyPart(it), depth + 1) } }
            Part.ATTACHMENT.equals(p.disposition, true) -> listOf(fileName(p) ?: "Anhang")
            else -> emptyList()
        }
    }.getOrDefault(emptyList())

    private fun toMail(a: Account, box: Mailbox, folder: IMAPFolder, m: Message, preview: String): Mail {
        // Bei Gesendet/Entwürfen ist der Empfänger die interessante Person
        val own = box == Mailbox.SENT || box == Mailbox.DRAFTS
        val addresses = if (own) m.getRecipients(Message.RecipientType.TO) else m.from
        val who = addresses?.firstOrNull() as? InternetAddress
        // Nur der oberste Eintrag stammt sicher vom eigenen Mailserver
        val auth = m.getHeader("Authentication-Results")?.firstOrNull()?.lowercase() ?: ""
        fun yes(header: String) = m.getHeader(header)?.firstOrNull()?.trim()?.startsWith("yes", true) == true
        return Mail(
            account = a.email,
            uid = folder.getUID(m),
            from = who?.personal ?: who?.address ?: "Unbekannt",
            fromAddress = who?.address ?: "",
            subject = m.subject ?: "(kein Betreff)",
            date = (m.receivedDate ?: m.sentDate ?: Date(0)).time,
            unread = !m.isSet(Flags.Flag.SEEN),
            bulk = m.getHeader("List-Unsubscribe") != null ||
                m.getHeader("Precedence")?.any { it.equals("bulk", true) } == true,
            attachments = if (m.isMimeType("multipart/mixed")) attachmentNames(m) else emptyList(),
            preview = decodeEntities(preview),
            box = box,
            dmarcFail = "dmarc=fail" in auth,
            spfFail = "spf=fail" in auth && "dkim=pass" !in auth,
            serverSpam = yes("X-Spam-Flag") || yes("X-Spam-Status"),
            unverified = "spf=none" in auth && "dmarc=none" in auth && "dkim=pass" !in auth,
            brokenSignature = ("dkim=permerror" in auth || "dkim=fail" in auth) && "dkim=pass" !in auth,
            size = runCatching { m.size.toLong() }.getOrDefault(0).coerceAtLeast(0),
        )
    }

    private fun firstText(p: Part, depth: Int = 0): String? {
        if (depth > 6 || Part.ATTACHMENT.equals(p.disposition, true)) return null
        if (p.isMimeType("text/plain")) return if (p.size < 200_000) p.content.toString() else null
        if (p.isMimeType("text/html")) return if (p.size < 400_000) stripHtml(p.content.toString()) else null
        if (p.isMimeType("multipart/*")) {
            val mp = p.content as Multipart
            var stub: String? = null
            for (i in 0 until mp.count) firstText(mp.getBodyPart(i), depth + 1)?.let {
                if (it.isNotBlank()) if (onlyHtml(it)) stub = it else return it
            }
            return stub
        }
        return null
    }

    /** Textfassungen wie "Diese Mail gibt es nur als HTML" sagen nichts; dann zählt die HTML-Fassung. */
    fun onlyHtml(text: String) = text.length < 3000 && htmlOnly.containsMatchIn(text)

    private val htmlOnly = Regex("(?i)(nur|ausschlie(ß|ss)lich)[^.]{0,40}HTML|HTML[- ](Version|Format|Ansicht)[^.]{0,20}(versendet|verschickt|verfügbar)|only[^.]{0,30}HTML")

    fun stripHtml(html: String) = html
        .replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</tr>"), "\n")
        .replace(Regex("<[^>]*>"), " ")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .replace(Regex("[ \\t\\u200c]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n").trim()

    /** Die nächsten [count] Mails im Posteingang, die älter als [beforeUid] sind. */
    fun loadOlder(a: Account, beforeUid: Long, count: Int, box: Mailbox = Mailbox.INBOX): List<Mail> =
        withBox(a, box, lane = true, urgent = box != Mailbox.INBOX) { _, folder ->
            if (beforeUid <= 1) return@withBox emptyList()
            val messages = folder.getMessagesByUID(1, beforeUid - 1).filterNotNull().takeLast(count).toTypedArray()
            folder.fetch(messages, profile())
            messages.filterNot { it.isSet(Flags.Flag.DELETED) }.map { toMail(a, box, folder, it, "") }
        }

    /**
     * Die neuesten [limit] Mails. Mit [known] wird abgeglichen statt neu geladen: Für bekannte Mails
     * kommen nur UID und Status vom Server, Gelöschtes fällt weg, Neues wird nachgeholt.
     */
    fun load(a: Account, box: Mailbox = Mailbox.INBOX, limit: Int = PAGE, known: Map<Long, Mail> = emptyMap()): List<Mail> =
        withBox(a, box, lane = true, urgent = box != Mailbox.INBOX) { _, folder ->
            val count = folder.messageCount
            if (count == 0) return@withBox emptyList()
            val newest = folder.getMessages(maxOf(1, count - limit + 1), count)
            val latest = newest.takeLast(40).toSet()
            fun read(m: Message): Mail {
                val uid = folder.getUID(m)
                val preview = known[uid]?.preview?.takeIf { it.isNotEmpty() }
                    ?: if (m in latest) {
                        runCatching { firstText(m)?.replace(Regex("\\s+"), " ")?.trim()?.take(400) }.getOrNull() ?: ""
                    } else ""
                return toMail(a, box, folder, m, preview)
            }
            if (known.isEmpty()) {
                folder.fetch(newest, profile())
                return@withBox newest.filterNot { it.isSet(Flags.Flag.DELETED) }.map(::read)
            }
            val all = folder.messages
            folder.fetch(all, FetchProfile().apply { add(UIDFolder.FetchProfileItem.UID); add(FetchProfile.Item.FLAGS) })
            val present = all.filterNot { it.isSet(Flags.Flag.DELETED) }
            val oldest = known.keys.min()
            val recent = newest.toSet()
            // Neu, oder aus der ersten Version ohne Größenangabe
            val wanted = present.filter {
                val old = known[folder.getUID(it)]
                if (old == null) it in recent || folder.getUID(it) > oldest else old.size == 0L && it in recent
            }.toTypedArray()
            folder.fetch(wanted, profile())
            val fresh = wanted.associate { folder.getUID(it) to read(it) }
            present.mapNotNull { m ->
                val uid = folder.getUID(m)
                fresh[uid] ?: known[uid]?.copy(unread = !m.isSet(Flags.Flag.SEEN))
            }
        }

    /** Belegter und verfügbarer Speicher in Bytes, falls der Anbieter das verrät. */
    fun quota(a: Account): Pair<Long, Long>? = withStore(a, Lane.SEARCH) { store ->
        if (!store.hasCapability("QUOTA")) return@withStore null
        store.getQuota("INBOX").flatMap { it.resources.orEmpty().toList() }
            .firstOrNull { it.name.equals("STORAGE", true) }?.let { it.usage * 1024 to it.limit * 1024 }
    }

    private val searched = listOf(Mailbox.INBOX, Mailbox.ARCHIVE, Mailbox.SENT)
    private const val MAX_HITS = 2000

    private fun <T> reading(a: Account, box: Mailbox, block: (IMAPFolder) -> T): T? = withStore(a, Lane.SEARCH) { store ->
        val folder = find(store, box) ?: return@withStore null
        folder.open(ImapBox.READ_ONLY)
        try {
            block(folder)
        } finally {
            runCatching { folder.close(false) }
        }
    }

    private fun term(q: SearchQuery): SearchTerm? {
        val terms = mutableListOf<SearchTerm>()
        if (q.text.isNotBlank()) q.text.trim().let { terms += OrTerm(arrayOf(FromStringTerm(it), SubjectTerm(it), BodyTerm(it))) }
        if (q.from.isNotBlank()) terms += FromStringTerm(q.from.trim())
        if (q.subject.isNotBlank()) terms += SubjectTerm(q.subject.trim())
        if (q.body.isNotBlank()) terms += BodyTerm(q.body.trim())
        if (q.unread) terms += FlagTerm(Flags(Flags.Flag.SEEN), false)
        // Einen Tag Luft: der Server vergleicht nur das Datum, genau gefiltert wird am Gerät
        if (q.since > 0) terms += ReceivedDateTerm(ComparisonTerm.GE, Date(q.since - 86_400_000L))
        if (q.until > 0) terms += ReceivedDateTerm(ComparisonTerm.LT, Date(q.until))
        return if (terms.size > 1) AndTerm(terms.toTypedArray()) else terms.firstOrNull()
    }

    /** Sucht ordnerweise auf dem Server und meldet je Ordner die Treffer (UIDs, neueste zuerst). */
    fun searchIds(a: Account, q: SearchQuery, found: (Mailbox, List<Long>) -> Unit) {
        val term = term(q)
        for (box in searched) {
            reading(a, box) { folder ->
                val hits = if (term != null) folder.search(term) else {
                    val count = folder.messageCount
                    if (count == 0) emptyArray<Message>() else folder.getMessages(maxOf(1, count - MAX_HITS + 1), count)
                }
                val newest = hits.takeLast(MAX_HITS).reversed()
                // IMAP kann nicht nach Anhängen suchen: die Struktur blockweise holen und hier aussortieren,
                // statt jede Mail einzeln nachzuladen. Jeder Block wird gleich gemeldet.
                newest.chunked(if (q.attachment) 250 else MAX_HITS).forEach { block ->
                    val messages = block.toTypedArray<Message>()
                    folder.fetch(messages, FetchProfile().apply {
                        add(UIDFolder.FetchProfileItem.UID)
                        if (q.attachment) add(FetchProfile.Item.CONTENT_INFO)
                    })
                    val wanted = if (!q.attachment) messages.toList() else messages.filter { m ->
                        runCatching { m.isMimeType("multipart/mixed") && attachmentNames(m).isNotEmpty() }.getOrDefault(false)
                    }
                    if (wanted.isNotEmpty()) found(box, wanted.map { folder.getUID(it) })
                }
            }
        }
    }

    /** Nur die Abmelde-Kopfzeile, um den Knopf nur bei echten Newslettern zu zeigen. */
    fun unsubscribeHeader(a: Account, box: Mailbox, uid: Long): String? = reading(a, box) { folder ->
        folder.getMessageByUID(uid)?.getHeader("List-Unsubscribe")?.joinToString()
    }

    /** Eine Seite Treffer abholen. */
    /** Alle Kopfzeilen einer Mail, wie der Server sie hat (nur zur Ansicht im Debug). */
    fun headers(a: Account, box: Mailbox, uid: Long): String = reading(a, box) { folder ->
        val message = folder.getMessageByUID(uid) as? javax.mail.internet.MimeMessage ?: return@reading null
        message.allHeaderLines.toList().joinToString("\n").take(60_000)
    } ?: error("Die Mail ist nicht mehr auf dem Server")

    fun byUids(a: Account, box: Mailbox, uids: List<Long>): List<Mail> = reading(a, box) { folder ->
        val messages = messages(folder, uids)
        folder.fetch(messages, profile())
        messages.map { toMail(a, box, folder, it, "") }
    } ?: emptyList()

    private fun leaves(p: Part, out: MutableList<Part>, depth: Int = 0) {
        if (depth > 8) return
        if (p.isMimeType("multipart/*") && !Part.ATTACHMENT.equals(p.disposition, true)) {
            val mp = p.content as Multipart
            for (i in 0 until mp.count) leaves(mp.getBodyPart(i), out, depth + 1)
        } else out += p
    }

    private fun isAttachment(p: Part) = Part.ATTACHMENT.equals(p.disposition, true) ||
        !(p.isMimeType("text/plain") || p.isMimeType("text/html"))

    private fun bytes(p: Part): ByteArray = ByteArrayOutputStream().also { out -> p.inputStream.use { it.copyTo(out) } }.toByteArray()

    private fun fileName(p: Part) = p.fileName?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }

    /** Sucht eine gemerkte Mail wieder (ihre Nummer ändert sich beim Verschieben) und liefert sie im Original. */
    fun original(a: Account, address: String, date: Long, subject: String): ByteArray? {
        for (box in listOf(Mailbox.SPAM, Mailbox.INBOX, Mailbox.ARCHIVE, Mailbox.TRASH)) {
            val found = reading(a, box) { folder ->
                folder.search(FromStringTerm(address)).takeLast(50).firstOrNull { m ->
                    val mail = toMail(a, box, folder, m, "")
                    mail.date == date && mail.subject == subject
                }?.let { m -> if (m.size > 5_000_000) null else ByteArrayOutputStream().also { m.writeTo(it) }.toByteArray() }
            }
            if (found != null) return found
        }
        return null
    }

    /** Die Mail im Originalformat (.eml, RFC 822) samt Anhängen. */
    fun writeOriginal(a: Account, box: Mailbox, uid: Long, out: java.io.OutputStream) = withBox(a, box) { _, folder ->
        val m = folder.getMessageByUID(uid) ?: error("Mail nicht mehr vorhanden")
        m.writeTo(out)
    }

    /** Wer eine Mail öffnet ([markRead]), bekommt eine eigene Verbindung und wartet auf nichts anderes. */
    fun body(a: Account, box: Mailbox, uid: Long, markRead: Boolean = true, background: Boolean = false): Body {
        val lane = if (background) Lane.SYNC else if (markRead) Lane.OPEN else Lane.USER
        return withStore(a, lane, urgent = !background) { store ->
            inFolder(store, box) { folder ->
                val m = folder.getMessageByUID(uid) as MimeMessage? ?: error("Mail nicht mehr vorhanden")
                read(m).also { if (markRead) folder.setFlags(arrayOf<Message>(m), Flags(Flags.Flag.SEEN), true) }
            }
        }
    }

    /** Viele Texte auf einmal fürs Offline-Lesen: Ordner und Aufbau der Mails werden nur einmal abgefragt. */
    fun bodies(a: Account, box: Mailbox, uids: List<Long>, each: (Long, Body) -> Unit) = withStore(a, Lane.BULK) { store ->
        inFolder(store, box) { folder ->
        val found = messages(folder, uids)
        folder.fetch(found, FetchProfile().apply { add(FetchProfile.Item.CONTENT_INFO); add(UIDFolder.FetchProfileItem.UID) })
        for (m in found) {
            // Eine kaputte Mail soll die übrigen nicht aufhalten
            val body = try { read(m as MimeMessage) } catch (e: javax.mail.MessagingException) { if (!folder.isOpen) throw e else continue } catch (e: java.io.IOException) { if (!folder.isOpen) throw e else continue }
            each(folder.getUID(m), body)
        }
        }
    }

    private fun read(m: MimeMessage): Body {
        val parts = mutableListOf<Part>().also { leaves(m, it) }
        var text = ""
        var html: String? = null
        val inline = mutableMapOf<String, String>()
        val files = mutableListOf<Attachment>()
        val plain = parts.filter { !isAttachment(it) && it.isMimeType("text/plain") }
        val textBytes = plain.sumOf { maxOf(0, it.size) }
        // Riesiger reiner Text neben einer HTML-Fassung: für Vorschau und Suche reicht der Anfang
        val limit = if (textBytes > HUGE_TEXT && parts.any { !isAttachment(it) && it.isMimeType("text/html") }) PREVIEW_TEXT else MAX_TEXT
        var cut = false
        parts.forEachIndexed { i, p ->
            val cid = (p as? MimeBodyPart)?.contentID?.trim('<', '>')
            when {
                !isAttachment(p) && p.isMimeType("text/plain") -> {
                    // Ein Zeichen mehr lesen verrät, ob etwas fehlt
                    val piece = textOf(p, limit - text.length + 1)
                    if (text.length + piece.length > limit) cut = true
                    text += piece.take(limit - text.length)
                }
                !isAttachment(p) -> html = (html ?: "") + textOf(p, MAX_HTML - (html?.length ?: 0))
                cid != null && p.isMimeType("image/*") && p.size < MAX_INLINE -> {
                    val type = p.contentType.substringBefore(';').trim().lowercase()
                    if (type.matches(Regex("image/[a-z0-9.+-]+"))) {
                        inline[cid] = "data:$type;base64," + java.util.Base64.getEncoder().encodeToString(bytes(p))
                    }
                    if (Part.ATTACHMENT.equals(p.disposition, true)) files += attachment(i, p)
                }
                else -> files += attachment(i, p)
            }
        }
        inline.forEach { (cid, data) -> html = html?.replace("cid:$cid", data) }
        return Body(
            text, html, files,
            m.getHeader("List-Unsubscribe", " "),
            m.getHeader("List-Unsubscribe-Post", " ")?.contains("One-Click", true) == true,
            m.getRecipients(Message.RecipientType.TO)?.joinToString { (it as InternetAddress).address } ?: "",
            m.getRecipients(Message.RecipientType.CC)?.joinToString { (it as InternetAddress).address } ?: "",
            textBytes, cut,
        )
    }

    /** Der ganze reine Text als UTF-8, Stück für Stück: auch riesige Mails liegen nie im Speicher. */
    fun writeText(a: Account, box: Mailbox, uid: Long, out: java.io.OutputStream) = withBox(a, box) { _, folder ->
        val m = folder.getMessageByUID(uid) as MimeMessage? ?: error("Mail nicht mehr vorhanden")
        val writer = out.writer(Charsets.UTF_8)
        for (p in mutableListOf<Part>().also { leaves(m, it) }) {
            if (!isAttachment(p) && p.isMimeType("text/plain")) reader(p).use { it.copyTo(writer) }
        }
        writer.flush()
    }

    private fun reader(p: Part): java.io.Reader {
        val charset = runCatching {
            java.nio.charset.Charset.forName(MimeUtility.javaCharset(javax.mail.internet.ContentType(p.contentType).getParameter("charset")!!))
        }.getOrDefault(Charsets.UTF_8)
        return p.inputStream.reader(charset)
    }

    /** Liest höchstens [limit] Zeichen; der Rest bleibt auf dem Server. */
    private fun textOf(p: Part, limit: Int): String {
        if (limit <= 0) return ""
        val out = StringBuilder()
        reader(p).use { input ->
            val chunk = CharArray(8 * 1024)
            while (out.length < limit) {
                val n = input.read(chunk, 0, minOf(chunk.size, limit - out.length))
                if (n < 0) break
                out.append(chunk, 0, n)
            }
        }
        return out.toString()
    }

    private fun attachment(i: Int, p: Part) =
        Attachment(i, fileName(p) ?: "Anhang", p.contentType.substringBefore(';').trim().lowercase(), maxOf(0, p.size))

    fun attachmentBytes(a: Account, box: Mailbox, uid: Long, index: Int, progress: (Int) -> Unit = {}): ByteArray = withBox(a, box) { _, folder ->
        val m = folder.getMessageByUID(uid) ?: error("Mail nicht mehr vorhanden")
        val parts = mutableListOf<Part>().also { leaves(m, it) }
        val out = ByteArrayOutputStream()
        parts[index].inputStream.use { input ->
            val chunk = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                out.write(chunk, 0, n)
                progress(out.size())
            }
        }
        out.toByteArray()
    }

    private fun messages(folder: IMAPFolder, uids: List<Long>): Array<Message> =
        folder.getMessagesByUID(uids.toLongArray()).filterNotNull().toTypedArray()

    fun setRead(a: Account, box: Mailbox, uids: List<Long>, read: Boolean, background: Boolean = false) = withBox(a, box, lane = background) { _, folder ->
        folder.setFlags(messages(folder, uids), Flags(Flags.Flag.SEEN), read)
    }

    private fun moveMessages(store: IMAPStore, from: IMAPFolder, list: Array<Message>, target: IMAPFolder) {
        if (list.isEmpty()) return
        if (store.hasCapability("MOVE")) {
            from.moveMessages(list, target)
        } else {
            from.copyMessages(list, target)
            from.setFlags(list, Flags(Flags.Flag.DELETED), true)
            if (store.hasCapability("UIDPLUS")) from.expunge(list)
        }
    }

    fun move(a: Account, box: Mailbox, uids: List<Long>, to: Mailbox) = withBox(a, box) { store, folder ->
        val target = find(store, to) ?: error("Ordner „${to.label}“ gibt es auf dem Server nicht")
        moveMessages(store, folder, messages(folder, uids), target)
    }

    /** Alle Mails eines Absenders aus dem Posteingang in den Papierkorb. */
    fun trashFrom(a: Account, address: String) = withBox(a, Mailbox.INBOX) { store, folder ->
        val target = find(store, Mailbox.TRASH) ?: error("Kein Papierkorb auf dem Server gefunden")
        val hits = folder.search(FromStringTerm(address)).filter {
            (it.from?.firstOrNull() as? InternetAddress)?.address.equals(address, true)
        }.toTypedArray<Message>()
        moveMessages(store, folder, hits, target)
    }

    private fun session(a: Account) = Session.getInstance(Properties().apply {
        put("mail.smtp.auth", "true")
        put("mail.smtp.ssl.checkserveridentity", "true")
        put("mail.smtp.connectiontimeout", "15000")
        put("mail.smtp.timeout", "60000")
        if (a.smtpPort == 465) {
            put("mail.smtp.ssl.enable", "true")
        } else {
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.starttls.required", "true")
        }
        putAll(testProps)
    })

    fun compose(a: Account, o: Outgoing, strict: Boolean = true): MimeMessage = MimeMessage(session(a)).apply {
        setFrom(InternetAddress(a.email))
        fun recipients(type: Message.RecipientType, list: String) {
            if (list.isNotBlank()) {
                runCatching { setRecipients(type, InternetAddress.parse(list, strict)) }.onFailure { if (strict) throw it }
            }
        }
        recipients(Message.RecipientType.TO, o.to)
        recipients(Message.RecipientType.CC, o.cc)
        recipients(Message.RecipientType.BCC, o.bcc)
        setSubject(o.subject, "UTF-8")
        sentDate = Date()

        val inline = o.files.filter { it.inline }
        val attached = o.files.filterNot { it.inline }
        val ids = inline.mapIndexed { i, f -> f.name to "bild$i.${System.currentTimeMillis()}@mail" }.toMap()
        val plain = MimeBodyPart().apply { setText(o.text, "UTF-8") }
        val content: MimeMultipart? = if (inline.isNotEmpty()) {
            val html = MimeBodyPart().apply { setText(Html.of(o.text, ids), "UTF-8", "html") }
            val rich = wrap(MimeMultipart("related").apply {
                addBodyPart(html)
                inline.forEach { f ->
                    addBodyPart(filePart(f).apply { contentID = "<${ids[f.name]}>"; disposition = Part.INLINE })
                }
            })
            MimeMultipart("alternative").apply { addBodyPart(plain); addBodyPart(rich) }
        } else null

        if (attached.isEmpty()) {
            if (content != null) setContent(content) else setText(o.text, "UTF-8")
        } else {
            setContent(MimeMultipart("mixed").apply {
                addBodyPart(if (content != null) wrap(content) else plain)
                attached.forEach { addBodyPart(filePart(it).apply { disposition = Part.ATTACHMENT }) }
            })
        }
        saveChanges()
    }

    private fun wrap(mp: MimeMultipart) = MimeBodyPart().apply { setContent(mp) }

    private fun filePart(f: OutFile) = MimeBodyPart().apply {
        dataHandler = DataHandler(ByteArrayDataSource(f.bytes, f.type))
        fileName = MimeUtility.encodeText(f.name, "UTF-8", null)
    }

    private fun append(a: Account, box: Mailbox, m: MimeMessage, flag: Flags.Flag) = withStore(a) { store ->
        val folder = find(store, box) ?: return@withStore
        m.setFlag(flag, true)
        folder.appendMessages(arrayOf<Message>(m))
    }

    fun send(a: Account, o: Outgoing) {
        val s = session(a)
        val message = compose(a, o)
        s.getTransport("smtp").use { t ->
            t.connect(a.smtpHost, a.smtpPort, a.email, a.password)
            t.sendMessage(message, message.allRecipients)
        }
        // Gmail legt Gesendetes selbst ab
        if (!a.smtpHost.endsWith("gmail.com")) {
            runCatching { message.setRecipients(Message.RecipientType.BCC, null as String?); append(a, Mailbox.SENT, message, Flags.Flag.SEEN) }
        }
    }

    private const val DRAFT_ID = "X-Nico-Draft"

    /** Sichert den Entwurf und entfernt danach den älteren Stand mit derselben [id] und die Vorlage [replaces]. */
    fun saveDraft(a: Account, o: Outgoing, id: String = "", replaces: Long = 0) = withBox(a, Mailbox.DRAFTS) { store, folder ->
        val message = compose(a, o, strict = false)
        if (id.isNotEmpty()) message.setHeader(DRAFT_ID, id)
        message.setFlag(Flags.Flag.DRAFT, true)
        folder.appendMessages(arrayOf<Message>(message))
        // Wenn das Aufräumen scheitert, bleibt nur ein Doppel; der neue Stand ist sicher
        runCatching { removeDrafts(store, folder, id, replaces, keepNewest = true) }
        Unit
    }

    fun dropDraft(a: Account, id: String, replaces: Long = 0) = withBox(a, Mailbox.DRAFTS) { store, folder ->
        removeDrafts(store, folder, id, replaces, keepNewest = false)
    }

    private fun removeDrafts(store: IMAPStore, folder: IMAPFolder, id: String, replaces: Long, keepNewest: Boolean) {
        folder.messageCount // lässt den Server die eben angehängte Mail melden
        var old: List<Message> = if (id.isEmpty()) emptyList()
        else folder.search(javax.mail.search.HeaderTerm(DRAFT_ID, id)).sortedBy { folder.getUID(it) }
        if (keepNewest) old = old.dropLast(1)
        if (replaces > 0) old = old + listOfNotNull(folder.getMessageByUID(replaces))
        if (old.isEmpty()) return
        val list = old.toTypedArray()
        folder.setFlags(list, Flags(Flags.Flag.DELETED), true)
        if (store.hasCapability("UIDPLUS")) folder.expunge(list)
    }
}
