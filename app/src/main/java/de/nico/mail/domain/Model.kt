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
) {
    val hasAttachment get() = attachments.isNotEmpty()
    val key get() = "$account/$box/$uid"
    val category: String get() = Categorize.of(fromAddress, bulk)
    val relevant get() = category.isEmpty()
}

enum class Mailbox(val label: String) {
    INBOX("Posteingang"), DRAFTS("Entwürfe"), SENT("Gesendet"), ARCHIVE("Archiv"), TRASH("Papierkorb"), SPAM("Spam")
}

enum class Field(val label: String) { FROM("Absender"), SUBJECT("Betreff"), ATTACHMENT("Anhang") }

data class Condition(val field: Field, val value: String) {
    fun matches(m: Mail) = when (field) {
        Field.FROM -> m.from.contains(value, true) || m.fromAddress.contains(value, true)
        Field.SUBJECT -> m.subject.contains(value, true)
        Field.ATTACHMENT -> m.hasAttachment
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
) {
    fun matches(m: Mail) = m.key in manual || conditions.any { it.matches(m) }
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
    val spamCheck: Boolean = true,
    val notifications: Boolean = true,
    val defaultFrom: String = "",
    val blocked: Set<String> = emptySet(),
    /** Absender, deren externe Bilder sofort geladen werden. */
    val trusted: Set<String> = emptySet(),
)

/** JSON der Konfiguration; enthält nie Passwörter und darf deshalb synchronisiert werden. */
object Config {
    fun json(folders: List<Folder>): JSONArray {
        val a = JSONArray()
        folders.forEach { f ->
            val c = JSONArray()
            f.conditions.forEach { c.put(JSONObject().put("field", it.field.name).put("value", it.value)) }
            a.put(
                JSONObject().put("name", f.name).put("conditions", c).put("hide", f.hide)
                    .put("ticker", f.ticker.name).put("manual", JSONArray(f.manual.toList()))
            )
        }
        return a
    }

    fun folders(a: JSONArray): List<Folder> = List(a.length()) { i ->
        val o = a.getJSONObject(i)
        val c = o.optJSONArray("conditions") ?: JSONArray()
        val manual = o.optJSONArray("manual") ?: JSONArray()
        val conditions = List(c.length()) {
            val x = c.getJSONObject(it)
            Condition(Field.valueOf(x.getString("field")), x.getString("value"))
        }
        // Format der ersten Version
        val legacy = o.optString("match").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .flatMap { listOf(Condition(Field.FROM, it), Condition(Field.SUBJECT, it)) }
        Folder(
            o.getString("name"), conditions + legacy, o.optBoolean("hide"),
            TickerMode.valueOf(o.optString("ticker", "BOTH")),
            List(manual.length()) { manual.getString(it) }.toSet(),
        )
    }

    fun json(s: Settings): JSONObject = JSONObject()
        .put("days", s.days).put("swipeRight", s.swipeRight.name).put("swipeLeft", s.swipeLeft.name)
        .put("darkMails", s.darkMails).put("footer", s.footer)
        .put("currentFirst", s.currentFirst).put("logos", s.logos).put("spamCheck", s.spamCheck).put("notifications", s.notifications)
        .put("defaultFrom", s.defaultFrom).put("blocked", JSONArray(s.blocked.toList())).put("trusted", JSONArray(s.trusted.toList()))

    fun settings(o: JSONObject): Settings {
        val d = Settings()
        val blocked = o.optJSONArray("blocked") ?: JSONArray()
        val trusted = o.optJSONArray("trusted") ?: JSONArray()
        return Settings(
            o.optInt("days", d.days),
            SwipeAction.valueOf(o.optString("swipeRight", d.swipeRight.name)),
            SwipeAction.valueOf(o.optString("swipeLeft", d.swipeLeft.name)),
            footer = o.optString("footer"),
            currentFirst = o.optBoolean("currentFirst", true), logos = o.optBoolean("logos", true),
            notifications = o.optBoolean("notifications", true),
            defaultFrom = o.optString("defaultFrom"), blocked = List(blocked.length()) { blocked.getString(it) }.toSet(),
            trusted = List(trusted.length()) { trusted.getString(it) }.toSet(),
            darkMails = o.optBoolean("darkMails", true), spamCheck = o.optBoolean("spamCheck", true),
        )
    }
}
