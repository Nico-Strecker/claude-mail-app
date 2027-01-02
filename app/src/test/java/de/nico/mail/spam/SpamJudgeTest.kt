package de.nico.mail.spam

import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.domain.SpamMark
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import de.nico.mail.spam.domain.SpamJudge
import org.junit.Assert.assertEquals
import org.junit.Test

class SpamJudgeTest {
    private var settings = Settings()
    private var stored = emptyList<SpamMark>()
    private val judge = SpamJudge(
        settings = { settings },
        body = { null },
        written = { false },
        listed = { false },
        warned = emptyMap(), keepWarned = {},
        marks = emptyList(), keepMarks = { stored = it },
    )
    private val mail = Mail("ich@test.de", 1, "Erika", "erika@beispiel.de", "Hallo", 1000, true, false)

    @Test fun ownVerdictWinsAndCanBeTakenBack() {
        assertEquals(Risk.NONE, judge.verdict(mail).risk)
        judge.note(listOf(mail), "Spam")
        assertEquals(true, judge.verdict(mail).confirmed)
        assertEquals(1, stored.size)
        judge.forget(listOf(mail))
        assertEquals(Risk.NONE, judge.verdict(mail).risk)
    }

    @Test fun suspectedSenderIsOnlySuspected() {
        settings = Settings(suspects = setOf("erika@beispiel.de"))
        assertEquals(Risk.SUSPECT, judge.verdict(mail).risk)
    }
}
