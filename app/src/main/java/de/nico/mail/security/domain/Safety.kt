package de.nico.mail.security.domain

/** Schutz beim Laden fremder Bilder. */
object Safety {
    /**
     * SVG-Symbole werden nur zu einem Bild gerechnet, nie ausgeführt. Trotzdem abgelehnt: eigene
     * Entitäten, eingebettete Bilder und massenhaft wiederholte Teile, die das Handy lahmlegen könnten.
     */
    fun isSvg(b: ByteArray): Boolean {
        if (b.isEmpty() || b.size > 200_000 || b.any { it == 0.toByte() }) return false
        val text = String(b).removePrefix("\uFEFF").trimStart()
        if (!(text.startsWith("<svg") || text.startsWith("<?xml") || text.startsWith("<!--") || text.startsWith("<!DOCTYPE svg"))) return false
        return "<svg" in text && "<!ENTITY" !in text && "<image" !in text && text.split("<use").size <= 20
    }

    /** Nur echte Rasterbilder (PNG, ICO, JPEG, GIF, WEBP, BMP); nie SVG oder HTML. */
    fun isRaster(b: ByteArray): Boolean {
        fun starts(vararg magic: Int) = b.size > magic.size && magic.indices.all { b[it] == magic[it].toByte() }
        return starts(0x89, 0x50, 0x4E, 0x47) || starts(0, 0, 1, 0) || starts(0xFF, 0xD8, 0xFF) || starts(0x47, 0x49, 0x46, 0x38) ||
            starts(0x42, 0x4D) || (starts(0x52, 0x49, 0x46, 0x46) && b.size > 12 && String(b, 8, 4) == "WEBP")
    }

    /** Keine Adressen im eigenen Netz: ein Link darf nicht den Router oder das Handy selbst ansprechen. */
    fun isPublic(a: java.net.InetAddress): Boolean {
        val b = a.address
        val uniqueLocal = b.size == 16 && (b[0].toInt() and 0xFE) == 0xFC
        val carrier = b.size == 4 && b[0].toInt() == 100 && (b[1].toInt() and 0xC0) == 64
        return !(a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress || a.isAnyLocalAddress || a.isMulticastAddress || uniqueLocal || carrier)
    }
}
