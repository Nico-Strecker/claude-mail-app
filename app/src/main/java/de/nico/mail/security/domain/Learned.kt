package de.nico.mail.security.domain

import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.MailIndex
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Lernt aus dem eigenen Postfach statt aus festen Beispielen: Wie sieht hier Spam aus, wer schreibt
 * unter welchem Namen? Liegt nur im Arbeitsspeicher und verlässt das Gerät nicht.
 */
class Learned private constructor(
    private val spam: Map<String, Int>,
    private val ham: Map<String, Int>,
    private val spamTotal: Int,
    private val hamTotal: Int,
    /** Wie oft eine Adresse unbeanstandet geschrieben hat. */
    private val senders: Map<String, Int>,
    /** Absendername → Domains, von denen er bisher kam. */
    private val names: Map<String, Map<String, Int>>,
) {
    fun signals(m: Mail): List<Step> {
        // Wer schon öfter unbeanstandet geschrieben hat, ist bekannt
        if ((senders[m.fromAddress.lowercase()] ?: 0) >= KNOWN) return emptyList()
        val usual = names[name(m.from)].orEmpty()
        val foreign = m.from.contains('@').not() && usual.values.sum() >= 3 && domain(m.fromAddress) !in usual
        val (chance, clues) = chance(m)
        return listOf(
            Step("Dieser Name schrieb dir bisher von ${usual.keys.take(2).joinToString()}, jetzt von ${domain(m.fromAddress)}", foreign, 3),
            Step("Ähnelt dem Spam in deinem Postfach (auffällig: ${clues.joinToString()})", chance > 0.97, 3),
        )
    }

    /** Wahrscheinlichkeit für Spam (naiver Bayes über die deutlichsten Merkmale) und die stärksten Hinweise. */
    fun chance(m: Mail): Pair<Double, List<String>> {
        if (spamTotal < MIN_SPAM || hamTotal < MIN_HAM) return 0.0 to emptyList()
        val weighed = tokens(m).mapNotNull { token ->
            val bad = spam[token] ?: 0
            val good = ham[token] ?: 0
            if (bad + good < 3) null
            else token to ln(((bad + 0.5) / (spamTotal + 1)) / ((good + 0.5) / (hamTotal + 1)))
        }.sortedByDescending { abs(it.second) }.take(15)
        // Ein paar Wörter allein sagen zu wenig
        if (weighed.count { it.second > 0 } < 4) return 0.0 to emptyList()
        val sum = weighed.sumOf { it.second }
        val clues = weighed.filter { it.second > 0 }.map { it.first.substringAfter(':') }.take(3)
        return 1 / (1 + exp(-sum)) to clues
    }

    companion object {
        private const val MIN_SPAM = 20
        private const val MIN_HAM = 50
        private const val KNOWN = 2

        private fun domain(address: String) = address.substringAfter('@').lowercase().split('.').takeLast(2).joinToString(".")
        private fun name(from: String) = from.lowercase().trim()

        private fun tokens(m: Mail): Set<String> = buildSet {
            MailIndex.words(m.from).forEach { add("n:$it") }
            MailIndex.words(m.subject).forEach { add("s:$it") }
            MailIndex.words(m.preview.take(300)).forEach { add("t:$it") }
            add("d:${domain(m.fromAddress)}")
            add("e:${m.fromAddress.substringAfterLast('.').lowercase()}")
            if (Spam.oddName(m.fromAddress) > 0) add("f:Zahlenadresse")
        }

        /** [good] sind gelesene, behaltene Mails, [bad] der Spam-Ordner und von Hand Markiertes. */
        fun train(good: List<Mail>, bad: List<Mail>): Learned {
            fun count(mails: List<Mail>) = HashMap<String, Int>().also { map -> mails.forEach { m -> tokens(m).forEach { map.merge(it, 1, Int::plus) } } }
            val names = HashMap<String, HashMap<String, Int>>()
            good.forEach { names.getOrPut(name(it.from)) { HashMap() }.merge(domain(it.fromAddress), 1, Int::plus) }
            return Learned(
                count(bad), count(good), bad.size, good.size,
                good.groupingBy { it.fromAddress.lowercase() }.eachCount(), names,
            )
        }
    }
}
