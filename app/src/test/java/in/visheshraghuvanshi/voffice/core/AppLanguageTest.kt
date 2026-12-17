package `in`.visheshraghuvanshi.voffice.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppLanguageTest {
    @Test fun systemTagsMapOntoChoices() {
        assertEquals("pt-BR", AppLanguage.closest("pt-BR"))
        assertEquals("pt-BR", AppLanguage.closest("pt-PT"))
        assertEquals("in", AppLanguage.closest("id"))
        assertEquals("in", AppLanguage.closest("id-ID"))
        assertEquals("fr", AppLanguage.closest("fr-CA"))
        assertEquals("de", AppLanguage.closest("de"))
    }

    /** Every language in the picker has a translated strings file, so a choice never falls back to English silently. */
    @Test fun everyChoiceHasStrings() {
        val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        AppLanguage.choices.map { it.first }.filter { it != "en" }.forEach { tag ->
            val dir = "values-" + tag.replace("-", "-r")
            assertTrue("missing $dir", File(res, "$dir/strings.xml").isFile)
        }
    }
}
