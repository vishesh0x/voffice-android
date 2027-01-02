package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import documents.core.MacroProject
import documents.core.noMacros
import documents.core.saveMacros
import `in`.visheshraghuvanshi.voffice.core.MacroRules
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.Workbook
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The macros of a file: off at first, and a run only after a yes. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class MacroTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After fun allOff() { rule.mainClock.autoAdvance = true; MacroRules.forgetAll(ctx) }

    private fun project(ext: String, text: String): MacroProject {
        val p = noMacros(ext)!!.add()!!; val m = p.modules().last()
        return p.change(m.library, m.name, text)!!
    }

    private fun sheets(text: String, name: String = "sums.ods", also: (ByteArray) -> ByteArray = { it }): File {
        val s = Sheet("One"); s.set(0, 0, "1"); s.set(1, 0, "2")
        val b = ByteArrayOutputStream().also { Formats.writeSheet(Workbook(mutableListOf(s, Sheet("Two"))), name, it) }.toByteArray()
        val out = saveMacros(name, ByteArray(0), also(b), project(name.substringAfterLast('.'), text)).bytes!!
        return File(File(ctx.filesDir, "m${System.nanoTime()}").also { it.mkdirs() }, name).also { it.writeBytes(out) }
    }

    /** Puts [text] into the part [part] of a package, before [mark]. */
    private fun into(b: ByteArray, part: String, mark: String, text: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipInputStream(b.inputStream()).use { z -> ZipOutputStream(out).use { o ->
            while (true) {
                val e = z.nextEntry ?: break; val d = z.readBytes()
                o.putNextEntry(ZipEntry(e.name)); o.write(if (e.name == part) String(d).replaceFirst(mark, text + mark).toByteArray() else d); o.closeEntry()
            }
        } }
        return out.toByteArray()
    }

    /** Time passes without waiting for idle: a dialog with a text field does not go idle here, and a macro works on a thread of its own. */
    private fun wait(rounds: Int) = repeat(rounds) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(100); Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }
    /** What all windows show at this moment, read from the trees themselves: the finders of the rule wait for idle first. */
    private fun shown(): List<SemanticsNode> {
        fun under(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { under(it) }
        fun roots(v: View): List<ViewRootForTest> = listOfNotNull(v as? ViewRootForTest) + ((v as? ViewGroup)?.children?.flatMap { roots(it) }?.toList() ?: emptyList())
        return WindowInspector.getGlobalWindowViews().flatMap { roots(it) }.flatMap { under(it.semanticsOwner.rootSemanticsNode) }
    }
    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)
    private fun SemanticsNode.named(t: String) = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == t }
    private fun has(t: String) = shown().any { n -> n.words().any { t in it } }
    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!what()) { if (System.nanoTime() > end) throw AssertionError("it does not show in: " + shown().flatMap { it.words() }.filter { it.isNotBlank() }.joinToString().take(2000)); wait(1) }
    }
    /** The node that [pick] takes, as soon as it is there. */
    private fun node(pick: (SemanticsNode) -> Boolean): SemanticsNode { until { shown().any(pick) }; return shown().last(pick) }
    private fun SemanticsNode.click() { config[SemanticsActions.OnClick].action!!(); wait(2) }
    private fun tap(t: String) = node { n -> SemanticsActions.OnClick in n.config && (n.words().contains(t) || n.named(t)) && SemanticsActions.SetText !in n.config }.click()
    private fun write(now: (SemanticsNode) -> Boolean, t: String) { node { SemanticsActions.SetText in it.config && now(it) }.config[SemanticsActions.SetText].action!!(AnnotatedString(t)); wait(2) }

    private fun open(f: File) { shot("macro") { SheetScreen(Uri.fromFile(f), {}) }; rule.mainClock.autoAdvance = false; until { has("This file has macros. They are off.") } }
    private fun run() { tap("Macros…"); tap("Run") }
    private fun allow() = tap("Allow until the file closes")
    /** The formula bar shows the cell that is selected. */
    private fun cell(r: String, v: String) = until { shown().any { SemanticsActions.SetText in it.config && v in it.words() } && has(r) }

    private val writes = "Sub Main\n ThisComponent.Sheets(0).getCellByPosition(0, 0).String = \"done\"\nEnd Sub\n"

    @Test fun macrosAreOffUntilThePersonSaysYes() {
        open(sheets(writes)); cell("A1", "1")
        run()
        until { has("Let the macros in “sums.ods” run?") }
        tap("Keep them off")
        wait(5); cell("A1", "1")
        assertTrue("they stay off", has("This file has macros. They are off."))
        run(); allow()
        cell("A1", "done")
        until { has("The macro “Main” is done.") }
        assertFalse("no note after a yes", has("They are off."))
        // One step back takes all of it away.
        tap("Undo")
        cell("A1", "1")
        tap("Redo")
        cell("A1", "done")
    }

    @Test fun theQuestionSaysWhatTheMacrosWantToDoElsewhere() {
        open(sheets("Sub Main\n Shell(\"x\")\nEnd Sub\n")); run()
        until { has("start other programs") }
        assertTrue(has("Voffice does not let them do that."))
        tap("Always allow for this file")
        // It stops at the line, and the person can see it.
        until { has("The macro stopped with an error") }
        assertTrue(has("line 2."))
        tap("Show the line")
        until { has("Shell(\"x\")") }
        assertEquals("one file is on the list that stays", 1u, MacroRules.of(ctx).kept())
    }

    @Test fun aMacroAsksAndThePersonAnswers() {
        open(sheets("Sub Main\n Dim n\n n = InputBox(\"Your name\", \"Who\", \"Ann\")\n If MsgBox(\"Write \" & n & \"?\", 4, \"Sure\") = 6 Then ThisComponent.Sheets(0).getCellByPosition(0, 0).String = n\nEnd Sub\n"))
        run(); allow()
        until { has("Your name") }
        assertTrue("the words of a macro say where they come from", has("From a macro in “sums.ods”"))
        write({ "Ann" in it.words() }, "Eve")
        tap("OK")
        until { has("Write Eve?") }
        tap("Yes")
        cell("A1", "Eve")
    }

    @Test fun aLongMacroCanBeStopped() {
        open(sheets("Sub Main\n Dim i\n Do\n  i = i + 1\n Loop\nEnd Sub\n")); run(); allow()
        until { has("is working…") }
        tap("Stop")
        until { has("The macro stopped") }
        cell("A1", "1")
    }

    @Test fun aMacroThatAsksAgainAndAgainHasAWayOut() {
        open(sheets("Sub Main\n Do\n  MsgBox \"Again\"\n Loop\nEnd Sub\n")); run(); allow()
        repeat(3) { wait(3); until { has("Again") }; assertFalse(has("Stop the macro")); tap("OK") }
        until { has("Stop the macro") }
        tap("Stop the macro")
        until { !has("Again") }
    }

    @Test fun aNewSheetOfAMacroHasATab() {
        open(sheets("Sub Main\n ThisComponent.Sheets.insertNewByName(\"Third\", 2)\nEnd Sub\n")); run(); allow()
        until { has("Third") }
        tap("Undo")
        until { !has("Third") }
    }

    @Test fun aButtonStartsItsMacro() {
        val at = "svg:width=\"4cm\" svg:height=\"1cm\" svg:x=\"1cm\" svg:y=\"2cm\""
        val address = "vnd.sun.star.script:Standard.Module1.Main?language=Basic&amp;location=document"
        val shape = "<table:shapes xmlns:script=\"urn:oasis:names:tc:opendocument:xmlns:script:1.0\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\" xmlns:svg=\"urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0\">" +
            "<draw:rect draw:name=\"R\" $at><office:event-listeners><script:event-listener script:language=\"ooo:script\" script:event-name=\"dom:click\" xlink:href=\"$address\" xlink:type=\"simple\"/></office:event-listeners><text:p>Go on</text:p></draw:rect></table:shapes>"
        open(sheets(writes) { into(it, "content.xml", "<table:table-row", shape) })
        val b = node { it.named("Go on") }.boundsInRoot
        assertTrue("4 cm wide and 1 cm high: $b", b.width in 400f..600f && b.height in 100f..160f)
        tap("Go on")
        allow()
        cell("A1", "done")
    }

    @Test fun aDialogOfAMacro() {
        val form = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><dlg:window xmlns:dlg=\"http://openoffice.org/2000/dialog\" xmlns:script=\"http://openoffice.org/2000/script\" dlg:id=\"Dialog1\" dlg:left=\"10\" dlg:top=\"10\" dlg:width=\"160\" dlg:height=\"90\" dlg:title=\"Order\">" +
            "<dlg:bulletinboard><dlg:text dlg:id=\"L\" dlg:left=\"6\" dlg:top=\"8\" dlg:width=\"40\" dlg:height=\"10\" dlg:value=\"~Name\"/><dlg:textfield dlg:id=\"Name\" dlg:left=\"50\" dlg:top=\"6\" dlg:width=\"100\" dlg:height=\"12\"/>" +
            "<dlg:checkbox dlg:id=\"Fast\" dlg:left=\"6\" dlg:top=\"24\" dlg:width=\"100\" dlg:height=\"10\" dlg:value=\"Send it fast\" dlg:checked=\"false\"/>" +
            "<dlg:menulist dlg:id=\"Size\" dlg:left=\"6\" dlg:top=\"40\" dlg:width=\"60\" dlg:height=\"12\" dlg:dropdown=\"true\"><dlg:menupopup><dlg:menuitem dlg:value=\"Small\"/><dlg:menuitem dlg:value=\"Large\"/></dlg:menupopup></dlg:menulist>" +
            "<dlg:button dlg:id=\"Ok\" dlg:left=\"100\" dlg:top=\"70\" dlg:width=\"50\" dlg:height=\"14\" dlg:value=\"~Order it\" dlg:button-type=\"ok\" dlg:default=\"true\"/></dlg:bulletinboard></dlg:window>"
        val text = "Sub Main\n Dim d\n DialogLibraries.LoadLibrary(\"Standard\")\n d = CreateUnoDialog(DialogLibraries.Standard.Dialog1)\n If d.execute() = 1 Then\n" +
            "  ThisComponent.Sheets(0).getCellByPosition(0, 0).String = d.getControl(\"Name\").Text & \"/\" & d.getControl(\"Fast\").State & \"/\" & d.getControl(\"Size\").SelectedItem\n End If\nEnd Sub\n"
        val f = sheets(text)
        // The dialog goes beside the module.
        val b = ByteArrayOutputStream()
        ZipInputStream(f.readBytes().inputStream()).use { z -> ZipOutputStream(b).use { o ->
            while (true) { val e = z.nextEntry ?: break; val d = z.readBytes(); o.putNextEntry(ZipEntry(e.name)); o.write(d); o.closeEntry() }
            val x = "xmlns:library=\"http://openoffice.org/2000/library\""
            for ((n, t) in listOf("Dialogs/dialog-lc.xml" to "<library:libraries $x xmlns:xlink=\"http://www.w3.org/1999/xlink\"><library:library library:name=\"Standard\" library:link=\"false\"/></library:libraries>",
                "Dialogs/Standard/dialog-lb.xml" to "<library:library $x library:name=\"Standard\" library:readonly=\"false\" library:passwordprotected=\"false\"><library:element library:name=\"Dialog1\"/></library:library>",
                "Dialogs/Standard/Dialog1.xml" to form)) { o.putNextEntry(ZipEntry(n)); o.write(t.toByteArray()); o.closeEntry() }
        } }
        f.writeBytes(b.toByteArray())
        open(f); run(); allow()
        until { has("Order it") }
        assertTrue("its title and where it comes from", has("Order") && has("From a macro in “sums.ods”"))
        write({ it.named("Name") }, "Eve")
        tap("Send it fast")
        node { it.named("Size") && SemanticsActions.OnClick in it.config }.click()
        tap("Large")
        tap("Order it")
        cell("A1", "Eve/1/Large")
    }
}
