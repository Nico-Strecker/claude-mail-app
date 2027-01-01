package de.nico.mail.inbox

import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Verdict
import de.nico.mail.core.domain.VerdictCache
import org.junit.Assert.assertEquals
import org.junit.Test

class VerdictCacheTest {
    @Test fun checksAgainOnlyWhenSomethingChanged() {
        val cache = VerdictCache()
        var checks = 0
        fun ask(key: String, basis: String) = cache.get(key, basis) {
            checks++
            Verdict(Risk.SUSPECT, listOf(basis))
        }
        repeat(100) { ask("mail", "ungelesen") }
        assertEquals(1, checks)
        assertEquals(listOf("gelesen"), ask("mail", "gelesen").reasons)
        assertEquals(2, checks)
        ask("andere", "gelesen")
        repeat(100) { ask("mail", "gelesen") }
        assertEquals(3, checks)
    }
}
