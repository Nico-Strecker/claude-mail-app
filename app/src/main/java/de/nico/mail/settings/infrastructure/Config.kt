package de.nico.mail.settings.infrastructure

import de.nico.mail.settings.domain.NotifyMode
import de.nico.mail.folder.domain.RuleAction
import org.json.JSONArray
import org.json.JSONObject
import de.nico.mail.folder.domain.Condition
import de.nico.mail.folder.domain.Field
import de.nico.mail.folder.domain.Folder
import de.nico.mail.folder.domain.Rule
import de.nico.mail.folder.domain.TickerMode
import de.nico.mail.settings.domain.Settings
import de.nico.mail.settings.domain.SwipeAction
import de.nico.mail.ui.components.contactPhotos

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
        .put("currentFirst", s.currentFirst).put("logos", s.logos).put("spamCheck", s.spamCheck).put("notifications", s.notifications).put("push", s.push).put("notifyOther", s.notifyOther).put("notifyBy", JSONObject(s.notifyBy.mapValues { it.value.name }))
        .put("autoRead", JSONObject(s.autoRead)).put("autoReadExcept", JSONArray(s.autoReadExcept.toList()))
        .put("defaultFrom", s.defaultFrom).put("blocked", JSONArray(s.blocked.toList())).put("trusted", JSONArray(s.trusted.toList()))
        .put("suspects", JSONArray(s.suspects.toList())).put("inMenu", JSONArray(s.inMenu.toList()))
        .put("accountLooks", JSONObject(s.accountLooks)).put("offlineDays", s.offlineDays).put("offlineMin", s.offlineMin).put("replaceSearch", s.replaceSearch).put("selectionOrder", JSONArray(s.selectionOrder))
        .put("unsubscribed", JSONObject(s.unsubscribed)).put("accent", s.accent).put("offInfos", JSONArray(s.offInfos.toList())).put("marquee", s.marquee).put("dot", s.unreadDot).put("hiddenInfos", JSONArray(s.hiddenInfos.toList().takeLast(100))).put("contactPhotos", s.contactPhotos)
        .put("rules", JSONArray().also { a ->
            s.rules.forEach { r ->
                a.put(JSONObject().put("name", r.name).put("since", r.since).put("action", r.action.name).put("groups", JSONArray(r.groups.map { conditions(it) })))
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
            accountLooks = o.optJSONObject("accountLooks")?.let { j -> j.keys().asSequence().associateWith { j.getString(it) } } ?: emptyMap(),
            offlineDays = o.optInt("offlineDays", 7),
            offlineMin = o.optInt("offlineMin", 0),
            accent = o.optLong("accent", 0xFF94B872L),
            offInfos = o.optJSONArray("offInfos")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
            replaceSearch = o.optBoolean("replaceSearch", true),
            selectionOrder = o.optJSONArray("selectionOrder")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: Settings().selectionOrder,
            unsubscribed = o.optJSONObject("unsubscribed")?.let { j -> j.keys().asSequence().associateWith { j.getLong(it) } } ?: emptyMap(),
            hiddenInfos = o.optJSONArray("hiddenInfos")?.let { a -> List(a.length()) { a.getString(it) }.toSet() } ?: emptySet(), contactPhotos = o.optBoolean("contactPhotos"),
            rules = List(rules.length()) { i ->
                val r = rules.getJSONObject(i)
                val groups = r.getJSONArray("groups")
                Rule(r.getString("name"), List(groups.length()) { conditions(groups.getJSONArray(it)) }, r.optLong("since"),
                    RuleAction.entries.firstOrNull { it.name == r.optString("action") } ?: RuleAction.READ)
            },
            days = o.optInt("days", d.days),
            swipeRight = SwipeAction.valueOf(o.optString("swipeRight", d.swipeRight.name)),
            swipeLeft = SwipeAction.valueOf(o.optString("swipeLeft", d.swipeLeft.name)),
            footer = o.optString("footer"),
            currentFirst = o.optBoolean("currentFirst", true), logos = o.optBoolean("logos", true),
            notifications = o.optBoolean("notifications", true),
            push = o.optBoolean("push", false),
            notifyOther = o.optBoolean("notifyOther", true),
            notifyBy = o.optJSONObject("notifyBy")?.let { m ->
                m.keys().asSequence().mapNotNull { key -> NotifyMode.entries.firstOrNull { it.name == m.optString(key) }?.let { key to it } }.toMap()
            } ?: emptyMap(),
            autoRead = o.optJSONObject("autoRead")?.let { j -> j.keys().asSequence().associateWith { j.getInt(it) } } ?: emptyMap(),
            autoReadExcept = set("autoReadExcept"),
            defaultFrom = o.optString("defaultFrom"), blocked = List(blocked.length()) { blocked.getString(it) }.toSet(),
            trusted = List(trusted.length()) { trusted.getString(it) }.toSet(),
            darkMails = o.optBoolean("darkMails", true), spamCheck = o.optBoolean("spamCheck", true),
        )
    }
}
