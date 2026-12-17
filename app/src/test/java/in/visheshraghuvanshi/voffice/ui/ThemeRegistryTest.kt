package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Themes are stored by id: ids must be unique and stable, unknown or missing ids fall back to the default. */
class ThemeRegistryTest {
    @Test fun idsAndFallback() {
        val ids = AppThemes.all.map { it.id }
        assertEquals(ids.toSet().size, ids.size)
        assertEquals("paper", ids.first())   // released id: never rename
        assertEquals(AppThemes.default, AppThemes.byId(null))
        assertEquals(AppThemes.default, AppThemes.byId("gone"))
        // Classic was removed in 2.1.0: devices that stored it now get the default.
        assertEquals(AppThemes.default, AppThemes.byId("classic"))
        assertTrue(AppThemes.default in AppThemes.all)
    }
}
