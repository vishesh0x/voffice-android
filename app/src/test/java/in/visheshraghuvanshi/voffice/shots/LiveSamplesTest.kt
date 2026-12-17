package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.readDoc
import `in`.visheshraghuvanshi.voffice.office.readSheet
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import java.io.File

/**
 * Live pass over real-world files that are not in the repository (for example the public test files of Apache POI, pdf.js and
 * Apache Tika). Point LIVE_SAMPLES at a folder of files; without it the test is skipped.
 *
 * Each file is opened the way another app opens it (through [AppNav]), then: no error message may show, the overflow menu must open,
 * an edit is made and saved where the format can be written, the saved file is read back, and Back returns to Home.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class LiveSamplesTest(private val name: String) : ScreenTestBase() {
    companion object {
        private val dir = System.getenv("LIVE_SAMPLES")?.let(::File)?.takeIf { it.isDirectory }
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun files(): List<Array<Any>> = dir?.listFiles { f -> f.isFile && f.extension.lowercase() in setOf("docx", "doc", "odt", "rtf", "md", "txt", "xlsx", "xls", "ods", "csv", "pptx", "ppt", "odp", "pdf", "png", "jpg") }
            ?.sortedBy { it.name }?.map { arrayOf<Any>(it.name) } ?: listOf(arrayOf<Any>("none"))
    }

    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int) = ctx.getString(id)
    private fun exists(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun snap(step: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/live/${name.replace('.', '_')}-$step.png")

    @Test fun openUseSaveAndLeave() {
        assumeTrue("set LIVE_SAMPLES to a folder of sample files", dir != null)
        val f = File(ctx.filesDir, name); File(dir, name).copyTo(f, overwrite = true)
        val ext = f.extension.lowercase()
        shot("live/${name.replace('.', '_')}-open") { AppNav(Uri.fromFile(f), {}) }
        settle(30)

        // 1. It opened: none of the "can't open" messages.
        val errors = listOf(R.string.cant_open_document_msg, R.string.cant_open_spreadsheet_msg, R.string.cant_open_presentation_msg, R.string.cant_read_pdf_msg,
            R.string.cant_open_image_msg, R.string.file_cant_be_opened, R.string.image_format_unsupported, R.string.something_went_wrong, R.string.file_too_big_for_device)
        errors.forEach { assertFalse("$name shows: ${str(it)}", exists(hasText(str(it)))) }

        // 2. The overflow menu opens and closes.
        if (exists(hasContentDescription(str(R.string.more_actions)))) {
            rule.onAllNodesWithContentDescription(str(R.string.more_actions)).onFirst().performClick(); settle(8)
            snap("menu"); Espresso.pressBack(); settle(8)
        }

        // 3. Edit, save and read back where the format can be written in place.
        when (ext) {
            "docx", "odt", "rtf", "md", "txt" -> {
                val fields = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
                if (fields.isNotEmpty()) {
                    rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("LIVEEDIT "); settle()
                    if (exists(hasText(str(R.string.save)) and hasClickAction())) {
                        rule.onNode(hasText(str(R.string.save)) and hasClickAction()).performClick(); settle(30)
                        val text = Formats.readDoc(ctx, Uri.fromFile(f), f.name).paras.joinToString("\n") { it.text }
                        assertTrue("$name: the edit was saved", text.contains("LIVEEDIT"))
                    }
                    snap("edited")
                }
            }
            "xlsx", "ods", "csv" -> {
                val bar = hasSetTextAction() and hasImeAction(androidx.compose.ui.text.input.ImeAction.Done)
                if (exists(bar)) {
                    rule.onNode(bar).performTextReplacement("=6*7"); rule.onNode(bar).performImeAction(); settle()
                    assertTrue("$name: the formula shows its result", exists(hasText("42")))
                    if (exists(hasText(str(R.string.save)) and hasClickAction())) {
                        rule.onNode(hasText(str(R.string.save)) and hasClickAction()).performClick(); settle(30)
                        val wb = Formats.readSheet(ctx, Uri.fromFile(f), f.name)
                        assertTrue("$name: the formula was saved", wb.sheets.any { s -> (0 until s.rows).any { r -> (0 until s.cols).any { c -> s.shown(r, c) == "42" } } })
                    }
                    snap("edited")
                }
            }
            "pptx", "odp", "ppt", "pdf" -> {
                // Turn a page / slide where the screen offers it.
                listOf(R.string.next_page, R.string.next_slide).map(::str).firstOrNull { exists(hasContentDescription(it)) }?.let {
                    rule.onAllNodesWithContentDescription(it).onFirst().performClick(); settle(); snap("next")
                }
            }
        }

        // 4. Back leaves the file (answering "Discard" if the screen asks to save) and Home shows.
        rule.onAllNodesWithContentDescription(str(R.string.back)).onFirst().performClick(); settle()
        if (exists(hasText(str(R.string.discard)))) { rule.onNodeWithText(str(R.string.discard)).performClick(); settle() }
        settle(20)
        assertTrue("$name: back on Home", exists(hasText(str(R.string.search_files))) || exists(hasContentDescription(str(R.string.files))))
    }
}
