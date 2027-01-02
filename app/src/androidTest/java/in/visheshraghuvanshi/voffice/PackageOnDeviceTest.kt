package `in`.visheshraghuvanshi.voffice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.ZipFile

/** What the installed package must not hold. */
@RunWith(AndroidJUnit4::class)
class PackageOnDeviceTest {
    @Test fun noToolsOfDevelopersAreInThePackage() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationInfo
        val packages = listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()
        val found = packages.flatMap { p -> ZipFile(p).use { z -> z.entries().asSequence().map { it.name }.filter { it.substringAfterLast('/') == "DebugProbesKt.bin" }.toList() } }
        assertEquals(emptyList<String>(), found)
    }
}
