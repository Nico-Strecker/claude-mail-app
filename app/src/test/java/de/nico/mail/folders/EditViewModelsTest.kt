package de.nico.mail.folders

import de.nico.mail.core.model.Condition
import de.nico.mail.core.model.Field
import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Rule
import de.nico.mail.core.model.Settings
import de.nico.mail.folders.ui.FolderEditViewModel
import de.nico.mail.folders.ui.RuleEditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditViewModelsTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private val mails = MutableStateFlow(listOf(Mail("ich@test.de", 1, "Muster", "info@muster.de", "Hallo", 1000, true, false)))
    private val fromMuster = Condition(Field.FROM, "info@muster.de")

    @Test fun folderGetsASuggestedNameAndIsSaved() {
        val folders = MutableStateFlow(listOf(Folder("Muster", emptyList())))
        val model = FolderEditViewModel(null, folders, mails) { folders.value = it }
        model.edit { it.copy(conditions = listOf(fromMuster)) }
        assertEquals("Muster 2", model.state.value.name)
        assertEquals(1, model.state.value.hits.size)
        model.edit { it.copy(typed = "muster") }
        assertFalse(model.state.value.valid)
        model.save()
        assertEquals(1, folders.value.size)
        model.edit { it.copy(typed = "Neu") }
        model.save()
        assertEquals(listOf("Muster", "Neu"), folders.value.map { it.name })
    }

    @Test fun ruleStartsNowUnlessOldMailsAreWanted() {
        val settings = MutableStateFlow(Settings(rules = emptyList()))
        val model = RuleEditViewModel(null, settings, mails, { settings.value = settings.value.copy(rules = it) }, { 42L })
        model.edit { it.copy(groups = listOf(listOf(fromMuster), emptyList())) }
        model.save()
        val rule: Rule = settings.value.rules.single()
        assertEquals("Muster" to 42L, rule.name to rule.since)
        assertEquals(1, rule.groups.size)
    }
}
