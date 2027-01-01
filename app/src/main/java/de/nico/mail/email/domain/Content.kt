package de.nico.mail.email.domain


data class Attachment(val index: Int, val name: String, val type: String, val size: Int)

data class Body(
    val text: String,
    val html: String?,
    val attachments: List<Attachment>,
    val unsubscribe: String?,
    val oneClick: Boolean,
    val to: String,
    val cc: String = "",
    /** Größe des reinen Textes auf dem Server in Bytes. */
    val textBytes: Int = 0,
    /** Der reine Text wurde gekürzt; der Rest kommt seitenweise. */
    val cut: Boolean = false,
)

class OutFile(val name: String, val type: String, val bytes: ByteArray, val inline: Boolean)

data class Outgoing(
    val to: String,
    val cc: String,
    val bcc: String,
    val subject: String,
    val text: String,
    val files: List<OutFile>,
)
