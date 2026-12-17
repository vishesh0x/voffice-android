package `in`.visheshraghuvanshi.voffice

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device smoke test: the app installs, launches its main activity and loads the Rust core through JNA.
 * Everything deeper is covered on the JVM (Robolectric); this catches what only a real Android runtime can:
 * native library packaging per ABI, manifest/permissions, and Application start-up.
 */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @Test
    fun appLaunches() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("in.visheshraghuvanshi.voffice", context.packageName)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> assertNotNull(activity) }
        }
    }
}
