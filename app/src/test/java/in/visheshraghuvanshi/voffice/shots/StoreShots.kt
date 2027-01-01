package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInputSelection
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * The Play Store screenshot sets in every app language: only the screens the store images use,
 * once per locale. Shot names are the same in every locale; the class name prefixes the output
 * file (StorePhoneDe-home.png, StoreTabletHi-home.png), and tools/store-media/render.js maps
 * each locale to its classes.
 *
 * Run one locale: ./gradlew :app:testDebugUnitTest --tests '*StorePhoneDe*' --tests '*StoreTabletDe*' -Pshots
 * Without -Pshots these still compose in CI as smoke tests, so nothing here asserts on translated
 * text: controls are found by their string resources, which resolve in the test locale.
 */

/** The 8 phone store screens. */
abstract class StorePhoneBase : ScreenTestBase() {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    @Test fun home() { withRecents(); open(null) }
    @Test fun reportDocx() = open("report.docx")
    @Test fun tools() = shot("tools") { `in`.visheshraghuvanshi.voffice.ui.ToolsScreen({ _, _ -> }, {}) }
    @Test fun salesXlsx() = open("sales.xlsx")
    @Test fun launchPptx() = open("launch.pptx")

    /** The format panel over a selected word (the ScreenFlowsTest flow, capture only). */
    @Test fun formatPanel() {
        val f = copyOf("report.docx")
        shot("flow-doc-format") { `in`.visheshraghuvanshi.voffice.ui.WordScreen(Uri.fromFile(f), onBack = {}, onOpenSaved = {}) }
        val field = rule.onNode(hasSetTextAction() and hasText("Second page"))
        field.performClick(); settle()
        field.performTextInputSelection(androidx.compose.ui.text.TextRange(0, 6)); settle()    // "Second"
        rule.onNodeWithContentDescription(str(R.string.text_format)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.strikethrough)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.larger_text)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.font)).performClick(); settle()
        rule.onNodeWithText("Georgia").performClick(); settle()
        rule.onNodeWithTag("#FFFF00").performClick(); settle()               // highlight yellow
        rule.onNodeWithTag("#C00000").performClick(); settle()               // text dark red
        rule.onNodeWithContentDescription(str(R.string.increase_indent)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.line_spacing)).performClick(); settle()
        rule.onNodeWithText("1.5").performClick(); settle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/${javaClass.simpleName}-flow-doc-format-panel.png")
    }

    /** The mail merge dialog with a preview filled in (the ScreenFlowsTest setup, capture only). */
    @Test fun mailMerge() {
        val m = DocModel(listOf(Para(PStyle.BODY, "Dear «Name», from «City».")))
        val data = `in`.visheshraghuvanshi.voffice.ui.MergeData("people.csv", listOf("Name", "City", "Phone"),
            listOf(mapOf("Name" to "Asha", "City" to "Pune", "Phone" to "1"), mapOf("Name" to "Ravi", "City" to "Delhi", "Phone" to "2")))
        shot("flow-doc-mailmerge") { `in`.visheshraghuvanshi.voffice.ui.MailMergeDialog(m, "letter", data, onData = {}, onInsert = {}, onDismiss = {}) }
    }

    @Test fun scans() = shot("scans") {
        `in`.visheshraghuvanshi.voffice.ui.ScansScreen({}, {}, {}, source = {
            val now = 1_780_000_000_000L
            listOf("Scan 2026-11-30 Receipt.pdf", "Scan 2026-11-28 Lease.pdf", "Scan 2026-11-20 ID card.pdf", "Scan 2026-11-02 Notes.pdf")
                .mapIndexed { i, n -> `in`.visheshraghuvanshi.voffice.core.DocEntry(corpus("letter.pdf").toString().replace("letter.pdf", "letter.pdf?$i"), n, 180_000L * (i + 1), now - i * 86_400_000L * 3) }
        })
    }
}

/** The 7 tablet store screens. */
abstract class StoreTabletBase : ScreenTestBase() {
    @Test fun home() { withRecents(); open(null) }
    @Test fun reportDocx() = open("report.docx")
    @Test fun tools() = shot("tools") { `in`.visheshraghuvanshi.voffice.ui.ToolsScreen({ _, _ -> }, {}) }
    @Test fun commentsDocx() = open("comments.docx")
    @Test fun salesXlsx() = open("sales.xlsx")
    @Test fun launchPptx() = open("launch.pptx")
    @Test fun homeDark() { withRecents(); open(null, dark = true) }
}

// One phone and one tablet class per app language. The qualifier locale comes first, as in
// ScreenShots.homeGerman; Indonesian is the legacy "in" code the resources use (values-in),
// and Brazilian Portuguese is pt-rBR (values-pt-rBR).

@Config(sdk = [36], qualifiers = "de-w412dp-h915dp-xxhdpi")
class StorePhoneDe : StorePhoneBase()

@Config(sdk = [36], qualifiers = "de-w1280dp-h800dp-land-xhdpi")
class StoreTabletDe : StoreTabletBase()

@Config(sdk = [36], qualifiers = "es-w412dp-h915dp-xxhdpi")
class StorePhoneEs : StorePhoneBase()

@Config(sdk = [36], qualifiers = "es-w1280dp-h800dp-land-xhdpi")
class StoreTabletEs : StoreTabletBase()

@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
class StorePhoneFr : StorePhoneBase()

@Config(sdk = [36], qualifiers = "fr-w1280dp-h800dp-land-xhdpi")
class StoreTabletFr : StoreTabletBase()

@Config(sdk = [36], qualifiers = "hi-w412dp-h915dp-xxhdpi")
class StorePhoneHi : StorePhoneBase()

@Config(sdk = [36], qualifiers = "hi-w1280dp-h800dp-land-xhdpi")
class StoreTabletHi : StoreTabletBase()

@Config(sdk = [36], qualifiers = "in-w412dp-h915dp-xxhdpi")
class StorePhoneIn : StorePhoneBase()

@Config(sdk = [36], qualifiers = "in-w1280dp-h800dp-land-xhdpi")
class StoreTabletIn : StoreTabletBase()

@Config(sdk = [36], qualifiers = "pt-rBR-w412dp-h915dp-xxhdpi")
class StorePhonePtBr : StorePhoneBase()

@Config(sdk = [36], qualifiers = "pt-rBR-w1280dp-h800dp-land-xhdpi")
class StoreTabletPtBr : StoreTabletBase()
