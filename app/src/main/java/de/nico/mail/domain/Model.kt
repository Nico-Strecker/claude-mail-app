package de.nico.mail.domain


import org.json.JSONArray
import org.json.JSONObject

data class Account(
    val email: String,
    val password: String,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
)

data class Mail(
    val account: String,
    val uid: Long,
    val from: String,
    val fromAddress: String,
    val subject: String,
    val date: Long,
    val unread: Boolean,
    val bulk: Boolean,
    val attachments: List<String> = emptyList(),
    val preview: String = "",
    val box: Mailbox = Mailbox.INBOX,
    /** Prüfergebnisse des Mailservers aus den Kopfzeilen. */
    val dmarcFail: Boolean = false,
    val spfFail: Boolean = false,
    val serverSpam: Boolean = false,
    /** Größe auf dem Server in Bytes. */
    val size: Long = 0,
) {
    val hasAttachment get() = attachments.isNotEmpty()
    val key get() = "$account/$box/$uid"
    // Nur einmal je Mail berechnen: bei vollen Postfächern zählt das
    val category: String by lazy { Categorize.of(fromAddress, bulk) }
    val relevant get() = category.isEmpty()
}

enum class Mailbox(val label: String) {
    INBOX("Posteingang"), DRAFTS("Entwürfe"), SENT("Gesendet"), ARCHIVE("Archiv"), TRASH("Papierkorb"), SPAM("Spam")
}

/** Vorgemerktes Verschieben; [key] entspricht [Mail.key]. */
data class PendingMove(val account: String, val box: Mailbox, val uid: Long, val to: Mailbox, val tries: Int = 0) {
    val key get() = "$account/$box/$uid"
}

enum class Field(val label: String) { FROM("Absender"), SUBJECT("Betreff"), ATTACHMENT("Anhang"), AGE("Älter als") }

data class Condition(val field: Field, val value: String) {
    fun matches(m: Mail) = when (field) {
        Field.FROM -> m.from.contains(value, true) || m.fromAddress.contains(value, true)
        Field.SUBJECT -> m.subject.contains(value, true)
        Field.ATTACHMENT -> m.hasAttachment
        Field.AGE -> value.toLongOrNull()?.let { m.date < System.currentTimeMillis() - it * 86_400_000L } == true
    }
}

enum class TickerMode(val label: String) { BOTH("Neu und ungelesen"), NEW("Nur neu"), UNREAD("Nur ungelesen"), NONE("Nichts") }

/** Virtueller Ordner: die Mail bleibt im Postfach, die Zuordnung gibt es nur in der App. */
data class Folder(
    val name: String,
    val conditions: List<Condition> = emptyList(),
    val hide: Boolean = false,
    val ticker: TickerMode = TickerMode.BOTH,
    /** Von Hand zugeordnete Mails (Mail.key). */
    val manual: Set<String> = emptySet(),
    /** true: alle Bedingungen müssen zutreffen (UND), sonst reicht eine (ODER). */
    val all: Boolean = false,
) {
    fun matches(m: Mail) = m.key in manual ||
        conditions.isNotEmpty() && if (all) conditions.all { it.matches(m) } else conditions.any { it.matches(m) }
}

/** Markiert passende neue Mails als gelesen. [since] = 0 gilt auch für vorhandene. */
data class Rule(val name: String, val groups: List<List<Condition>>, val since: Long = 0) {
    // "Älter als" meint immer auch vorhandene Mails
    fun matches(m: Mail) = groups.any { g ->
        g.isNotEmpty() && (m.date >= since || g.any { it.field == Field.AGE }) && g.all { it.matches(m) }
    }
}

enum class SwipeAction(val label: String) { READ("Gelesen"), TRASH("Papierkorb"), ARCHIVE("Archiv"), FOLDER("In Ordner") }

data class Settings(
    val days: Int = 7,
    val swipeRight: SwipeAction = SwipeAction.READ,
    val swipeLeft: SwipeAction = SwipeAction.TRASH,
    val darkMails: Boolean = true,
    val footer: String = "",
    val currentFirst: Boolean = true,
    val logos: Boolean = true,
    val logoService: Boolean = false,
    val spamCheck: Boolean = true,
    val notifications: Boolean = true,
    val defaultFrom: String = "",
    val blocked: Set<String> = emptySet(),
    /** Absender, deren externe Bilder sofort geladen werden. */
    val trusted: Set<String> = emptySet(),
    val rules: List<Rule> = emptyList(),
    /** Von Hand als "vermutlich Spam" markierte Absender. */
    val suspects: Set<String> = emptySet(),
    /** Knöpfe der Mailansicht, die ins ⋮-Menü gewandert sind. */
    val inMenu: Set<String> = emptySet(),
    val marquee: Boolean = true,
    val unreadDot: Boolean = true,
    /** Absenderbild aus den Kontakten des Handys, nur mit Zustimmung. */
    val contactPhotos: Boolean = false,
    /** Ausgeblendete Hinweis-Boxen ("art:mail"). */
    val hiddenInfos: Set<String> = emptySet(),
)

private fun conditions(list: List<Condition>) = JSONArray().also { a ->
    list.forEach { a.put(JSONObject().put("field", it.field.name).put("value", it.value)) }
}

private fun conditions(a: JSONArray) = List(a.length()) {
    val x = a.getJSONObject(it)
    Condition(Field.valueOf(x.getString("field")), x.getString("value"))
}

/** JSON der Konfiguration; enthält nie Passwörter und darf deshalb synchronisiert werden. */
object Config {
    fun json(folders: List<Folder>): JSONArray {
        val a = JSONArray()
        folders.forEach { f ->
            a.put(
                JSONObject().put("name", f.name).put("conditions", conditions(f.conditions)).put("hide", f.hide).put("all", f.all)
                    .put("ticker", f.ticker.name).put("manual", JSONArray(f.manual.toList()))
            )
        }
        return a
    }

    fun folders(a: JSONArray): List<Folder> = List(a.length()) { i ->
        val o = a.getJSONObject(i)
        val c = o.optJSONArray("conditions") ?: JSONArray()
        val manual = o.optJSONArray("manual") ?: JSONArray()
        val conditions = conditions(c)
        // Format der ersten Version
        val legacy = o.optString("match").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .flatMap { listOf(Condition(Field.FROM, it), Condition(Field.SUBJECT, it)) }
        Folder(
            o.getString("name"), conditions + legacy, o.optBoolean("hide"),
            TickerMode.valueOf(o.optString("ticker", "BOTH")),
            List(manual.length()) { manual.getString(it) }.toSet(),
            o.optBoolean("all"),
        )
    }

    fun json(s: Settings): JSONObject = JSONObject()
        .put("days", s.days).put("swipeRight", s.swipeRight.name).put("swipeLeft", s.swipeLeft.name)
        .put("darkMails", s.darkMails).put("footer", s.footer)
        .put("currentFirst", s.currentFirst).put("logos", s.logos).put("logoService", s.logoService).put("spamCheck", s.spamCheck).put("notifications", s.notifications)
        .put("defaultFrom", s.defaultFrom).put("blocked", JSONArray(s.blocked.toList())).put("trusted", JSONArray(s.trusted.toList()))
        .put("suspects", JSONArray(s.suspects.toList())).put("inMenu", JSONArray(s.inMenu.toList()))
        .put("marquee", s.marquee).put("dot", s.unreadDot).put("hiddenInfos", JSONArray(s.hiddenInfos.toList().takeLast(100))).put("contactPhotos", s.contactPhotos)
        .put("rules", JSONArray().also { a ->
            s.rules.forEach { r ->
                a.put(JSONObject().put("name", r.name).put("since", r.since).put("groups", JSONArray(r.groups.map { conditions(it) })))
            }
        })

    fun settings(o: JSONObject): Settings {
        val d = Settings()
        val blocked = o.optJSONArray("blocked") ?: JSONArray()
        val trusted = o.optJSONArray("trusted") ?: JSONArray()
        val rules = o.optJSONArray("rules") ?: JSONArray()
        fun set(key: String) = o.optJSONArray(key)?.let { a -> List(a.length()) { a.getString(it) }.toSet() } ?: emptySet()
        return Settings(
            suspects = set("suspects"), inMenu = set("inMenu"),
            marquee = o.optBoolean("marquee", true), unreadDot = o.optBoolean("dot", true),
            hiddenInfos = o.optJSONArray("hiddenInfos")?.let { a -> List(a.length()) { a.getString(it) }.toSet() } ?: emptySet(), contactPhotos = o.optBoolean("contactPhotos"),
            rules = List(rules.length()) { i ->
                val r = rules.getJSONObject(i)
                val groups = r.getJSONArray("groups")
                Rule(r.getString("name"), List(groups.length()) { conditions(groups.getJSONArray(it)) }, r.optLong("since"))
            },
            days = o.optInt("days", d.days),
            swipeRight = SwipeAction.valueOf(o.optString("swipeRight", d.swipeRight.name)),
            swipeLeft = SwipeAction.valueOf(o.optString("swipeLeft", d.swipeLeft.name)),
            footer = o.optString("footer"),
            currentFirst = o.optBoolean("currentFirst", true), logos = o.optBoolean("logos", true), logoService = o.optBoolean("logoService", false),
            notifications = o.optBoolean("notifications", true),
            defaultFrom = o.optString("defaultFrom"), blocked = List(blocked.length()) { blocked.getString(it) }.toSet(),
            trusted = List(trusted.length()) { trusted.getString(it) }.toSet(),
            darkMails = o.optBoolean("darkMails", true), spamCheck = o.optBoolean("spamCheck", true),
        )
    }
}
