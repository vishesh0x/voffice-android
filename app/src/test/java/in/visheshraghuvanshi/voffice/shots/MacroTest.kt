package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.runtime.Composable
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
import documents.core.readMacros
import documents.core.saveMacros
import `in`.visheshraghuvanshi.voffice.core.MacroRules
import `in`.visheshraghuvanshi.voffice.core.WriteBack
import `in`.visheshraghuvanshi.voffice.core.writeBackChecked
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.Workbook
import `in`.visheshraghuvanshi.voffice.office.readSheet
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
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

/** What the tests of macros need: files with macros, and ways to look at all windows and to press in them. */
abstract class MacroTestBase : ScreenTestBase() {
    protected val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After fun allOff() { rule.mainClock.autoAdvance = true; MacroRules.forgetAll(ctx) }

    protected fun project(ext: String, text: String): MacroProject {
        val p = noMacros(ext)!!.add()!!; val m = p.modules().last()
        return p.change(m.library, m.name, text)!!
    }

    protected fun saved(b: ByteArray, text: String, name: String): File {
        val out = saveMacros(name, ByteArray(0), b, project(name.substringAfterLast('.'), text)).bytes!!
        return File(File(ctx.filesDir, "m${System.nanoTime()}").also { it.mkdirs() }, name).also { it.writeBytes(out) }
    }

    protected fun sheets(text: String, name: String = "sums.ods", formula: String? = null, also: (ByteArray) -> ByteArray = { it }): File {
        val s = Sheet("One"); s.set(0, 0, "1"); s.set(1, 0, "2"); formula?.let { s.set(0, 1, it) }
        val b = ByteArrayOutputStream().also { Formats.writeSheet(Workbook(mutableListOf(s, Sheet("Two"))), name, it) }.toByteArray()
        return saved(also(b), text, name)
    }

    /** Puts [text] into the part [part] of a package, before [mark]. */
    protected fun into(b: ByteArray, part: String, mark: String, text: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipInputStream(b.inputStream()).use { z -> ZipOutputStream(out).use { o ->
            while (true) {
                val e = z.nextEntry ?: break; val d = z.readBytes()
                o.putNextEntry(ZipEntry(e.name)); o.write(if (e.name == part) String(d).let { t -> val at = Regex(mark).find(t)!!.range.first; t.substring(0, at) + text + t.substring(at) }.toByteArray() else d); o.closeEntry()
            }
        } }
        return out.toByteArray()
    }

    /** Time passes without waiting for idle: a dialog with a text field does not go idle here, and a macro works on a thread of its own. */
    protected fun wait(rounds: Int) = repeat(rounds) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(100); Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }
    /** What all windows show at this moment, read from the trees themselves: the finders of the rule wait for idle first. */
    protected fun shown(): List<SemanticsNode> {
        fun under(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { under(it) }
        fun roots(v: View): List<ViewRootForTest> = listOfNotNull(v as? ViewRootForTest) + ((v as? ViewGroup)?.children?.flatMap { roots(it) }?.toList() ?: emptyList())
        return WindowInspector.getGlobalWindowViews().flatMap { roots(it) }.flatMap { under(it.semanticsOwner.rootSemanticsNode) }
    }
    protected fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)
    protected fun SemanticsNode.named(t: String) = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == t }
    protected fun has(t: String) = shown().any { n -> n.words().any { t in it } }
    protected fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!what()) { if (System.nanoTime() > end) throw AssertionError("it does not show in: " + shown().flatMap { it.words() + it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().map { d -> "[$d]" } }.filter { it.isNotBlank() }.joinToString().take(2000)); wait(1) }
    }
    /** The node that [pick] takes, as soon as it is there. */
    protected fun node(pick: (SemanticsNode) -> Boolean): SemanticsNode { until { shown().any(pick) }; return shown().last(pick) }
    protected fun SemanticsNode.click() { assertTrue(config[SemanticsActions.OnClick].action!!()); wait(2) }
    protected fun tap(t: String) = node { n -> SemanticsActions.OnClick in n.config && (n.words().contains(t) || n.named(t)) && SemanticsActions.SetText !in n.config }.click()
    protected fun write(now: (SemanticsNode) -> Boolean, t: String) { node { SemanticsActions.SetText in it.config && now(it) }.config[SemanticsActions.SetText].action!!(AnnotatedString(t)).let(::assertTrue); wait(2) }

    protected open fun open(f: File) = open { SheetScreen(Uri.fromFile(f), {}) }
    protected fun open(screen: @Composable () -> Unit) { shot("macro") { screen() }; rule.mainClock.autoAdvance = false; until { has("This file has macros. They are off.") } }
    protected fun run() { tap("Macros…"); tap("Run") }
    protected fun allow() = tap("Allow until the file closes")
    /** The formula bar shows the cell that is selected. */
    protected fun cell(r: String, v: String) = until { shown().any { SemanticsActions.SetText in it.config && v in it.words() } && has(r) }

    protected val writes = "Sub Main\n ThisComponent.Sheets(0).getCellByPosition(0, 0).String = \"done\"\nEnd Sub\n"
}

/** The macros of a sheet: off at first, and a run only after a yes. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class MacroTest : MacroTestBase() {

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

    /** The sheet shows [v] in a cell. */
    private fun shows(v: String) = until { shown().any { n -> v in n.words() && SemanticsActions.SetText !in n.config } }

    @Test fun formulasUseTheFunctionsOfMacrosAfterAYes() {
        open(sheets("Function Twice(x)\n Twice = x * 2 + 0.25\nEnd Function\n$writes", formula = "=Twice(A2)"))
        assertFalse("not before the yes", has("4.25"))
        run(); allow()
        shows("4.25")
    }

    @Test fun aSlowFunctionDoesNotHoldTheScreen() {
        open(sheets("Function Slow(x)\n Do\n Loop\nEnd Function\n$writes", formula = "=Slow(A2)"))
        tap("Macros…"); tap("Run"); allow()
        val from = System.nanoTime()
        until { has("The macro “Main” is done.") }
        wait(3)
        assertTrue("the screen waited", System.nanoTime() - from < 2_500_000_000)
        shows("#VALUE!")
    }

    @Test fun aDialogOfAMacro() {
        val form = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><dlg:window xmlns:dlg=\"http://openoffice.org/2000/dialog\" xmlns:script=\"http://openoffice.org/2000/script\" dlg:id=\"Dialog1\" dlg:left=\"10\" dlg:top=\"10\" dlg:width=\"160\" dlg:height=\"90\" dlg:title=\"Order\">" +
            "<dlg:bulletinboard><dlg:text dlg:id=\"L\" dlg:left=\"6\" dlg:top=\"8\" dlg:width=\"40\" dlg:height=\"10\" dlg:value=\"~Name\"/><dlg:textfield dlg:id=\"Name\" dlg:left=\"50\" dlg:top=\"6\" dlg:width=\"100\" dlg:height=\"12\"/>" +
            "<dlg:text dlg:id=\"K\" dlg:left=\"6\" dlg:top=\"56\" dlg:width=\"40\" dlg:height=\"10\" dlg:value=\"Secret\"/><dlg:textfield dlg:id=\"Key\" dlg:left=\"50\" dlg:top=\"54\" dlg:width=\"100\" dlg:height=\"12\" dlg:echochar=\"*\" dlg:maxlength=\"4\"/>" +
            "<dlg:checkbox dlg:id=\"Fast\" dlg:left=\"6\" dlg:top=\"24\" dlg:width=\"100\" dlg:height=\"10\" dlg:value=\"Send it fast\" dlg:checked=\"false\"/>" +
            "<dlg:menulist dlg:id=\"Size\" dlg:left=\"6\" dlg:top=\"40\" dlg:width=\"60\" dlg:height=\"12\" dlg:dropdown=\"true\"><dlg:menupopup><dlg:menuitem dlg:value=\"Small\"/><dlg:menuitem dlg:value=\"Large\"/></dlg:menupopup></dlg:menulist>" +
            "<dlg:button dlg:id=\"Ok\" dlg:left=\"100\" dlg:top=\"70\" dlg:width=\"50\" dlg:height=\"14\" dlg:value=\"~Order it\" dlg:button-type=\"ok\" dlg:default=\"true\"/></dlg:bulletinboard></dlg:window>"
        val text = "Sub Main\n Dim d\n DialogLibraries.LoadLibrary(\"Standard\")\n d = CreateUnoDialog(DialogLibraries.Standard.Dialog1)\n If d.execute() = 1 Then\n" +
            "  ThisComponent.Sheets(0).getCellByPosition(0, 0).String = d.getControl(\"Name\").Text & \"/\" & d.getControl(\"Fast\").State & \"/\" & d.getControl(\"Size\").SelectedItem & \"/\" & d.getControl(\"Key\").Text\n End If\nEnd Sub\n"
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
        write({ it.named("Secret") }, "abcdef")
        assertTrue("its letters do not show", SemanticsProperties.Password in node { it.named("Secret") }.config)
        tap("Send it fast")
        node { it.named("Size") && SemanticsActions.OnClick in it.config }.click()
        tap("Large")
        tap("Order it")
        cell("A1", "Eve/1/Large/abcd")
    }
}

/** The macros of a text document. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class MacroWordTest : MacroTestBase() {
    override fun open(f: File) = open { WordScreen(Uri.fromFile(f), {}, {}) }

    private fun doc(text: String, name: String, also: (ByteArray) -> ByteArray = { it }): File {
        val m = DocModel(listOf(Para(PStyle.BODY, "First line"), Para(PStyle.BODY, "Second line"))); m.header = "Head"
        return saved(also(ByteArrayOutputStream().also { Formats.writeDoc(m, name, it) }.toByteArray()), text, name)
    }

    @Test fun aMacroOfWordChangesTheTextAsOneStep() {
        open(doc("Sub Main()\n  ActiveDocument.Paragraphs(1).Range.Text = \"By a macro\" & vbCr\n  ActiveDocument.Content.InsertAfter \" and more\"\nEnd Sub\n", "letter.docm"))
        assertTrue(has("First line"))
        run()
        until { has("Let the macros in “letter.docm” run?") }
        allow()
        until { has("By a macro") && has("Second line and more") }
        assertFalse(has("First line"))
        tap("Undo")
        until { has("First line") && !has("By a macro") && !has("and more") }
        tap("Redo")
        until { has("By a macro") && has("Second line and more") }
    }

    @Test fun aMacroThatOnlyReadsLeavesNoStep() {
        open(doc("Sub Main()\n  MsgBox ActiveDocument.Paragraphs.Count\nEnd Sub\n", "letter.docm")); run(); allow()
        until { has("From a macro in “letter.docm”") }
        assertTrue(has("2"))
        tap("OK")
        until { has("The macro “Main” is done.") }
        assertTrue("nothing to take back", shown().none { it.named("Undo") })
    }

    @Test fun aButtonInTheTextStartsItsMacro() {
        val r = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val button = "<w:p><w:r><w:object w:dxaOrig=\"1440\" w:dyaOrig=\"480\"><v:shape xmlns:v=\"urn:schemas-microsoft-com:vml\" id=\"_x0000_i1025\" alt=\"Go on\" style=\"width:72pt;height:24pt\"><v:imagedata xmlns:r=\"$r\" r:id=\"rId901\"/></v:shape>" +
            "<w:control xmlns:r=\"$r\" r:id=\"rId902\" w:name=\"GoButton\" w:shapeid=\"_x0000_i1025\"/></w:object></w:r></w:p>"
        val png = ByteArrayOutputStream().also { o -> android.graphics.Bitmap.createBitmap(144, 48, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(-0xff0100) }.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) }.toByteArray()
        val rels = "<Relationship Id=\"rId901\" Type=\"$r/image\" Target=\"media/button.png\"/><Relationship Id=\"rId902\" Type=\"$r/control\" Target=\"activeX/activeX1.xml\"/>"
        val click = "Private Sub GoButton_Click()\n  ActiveDocument.Content.Text = \"All new\"\nEnd Sub\n"
        val f = doc("Sub Other()\nEnd Sub\n", "letter.docm") { b ->
            val x = into(into(b, "word/document.xml", "<w:p[ >]", button), "word/_rels/document.xml.rels", "</Relationships>", rels)
            val out = ByteArrayOutputStream()
            ZipInputStream(x.inputStream()).use { z -> ZipOutputStream(out).use { o ->
                while (true) { val e = z.nextEntry ?: break; val d = z.readBytes(); o.putNextEntry(ZipEntry(e.name)); o.write(if (e.name == "[Content_Types].xml") String(d).replace("</Types>", "<Default Extension=\"png\" ContentType=\"image/png\"/></Types>").toByteArray() else d); o.closeEntry() }
                o.putNextEntry(ZipEntry("word/media/button.png")); o.write(png); o.closeEntry()
                o.putNextEntry(ZipEntry("word/activeX/activeX1.xml")); o.write("<ax:ocx xmlns:ax=\"http://schemas.microsoft.com/office/2006/activeX\" ax:classid=\"{D7053240-CE69-11CD-A777-00DD01143C57}\" ax:persistence=\"persistPropertyBag\"/>".toByteArray()); o.closeEntry()
            } }
            out.toByteArray()
        }
        // The text for a button is in the module of the document, which each file with macros has.
        val p = readMacros(f.readBytes())!!
        f.writeBytes(saveMacros(f.name, f.readBytes(), f.readBytes(), p.change("", "ThisDocument", click)!!).bytes!!)
        open(f)
        tap("Go on")
        allow()
        until { has("All new") }
        tap("Undo")
        until { has("First line") }
    }
}

/** The shapes and buttons of an OpenDocument text. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class MacroOpenTextTest : MacroTestBase() {
    override fun open(f: File) = open { WordScreen(Uri.fromFile(f), {}, {}) }

    @Test fun aButtonOfAnOpenTextStartsItsMacroAndABoxShowsItsWords() {
        val ns = "xmlns:form=\"urn:oasis:names:tc:opendocument:xmlns:form:1.0\" xmlns:script=\"urn:oasis:names:tc:opendocument:xmlns:script:1.0\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\" xmlns:svg=\"urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0\""
        val address = "vnd.sun.star.script:Standard.Module1.Main?language=Basic&amp;location=document"
        val forms = "<office:forms $ns><form:form form:name=\"F\"><form:button form:name=\"Go\" form:label=\"Go on\" xml:id=\"c1\" form:id=\"c1\"><office:event-listeners><script:event-listener script:language=\"ooo:script\" script:event-name=\"form:performaction\" xlink:href=\"$address\"/></office:event-listeners></form:button></form:form></office:forms>" +
            "<text:p $ns>Press <draw:control text:anchor-type=\"as-char\" svg:width=\"80pt\" svg:height=\"24pt\" draw:control=\"c1\"/><draw:frame text:anchor-type=\"paragraph\" svg:x=\"20pt\" svg:y=\"40pt\" svg:width=\"150pt\"><draw:text-box><text:p>In the box</text:p></draw:text-box></draw:frame></text:p>"
        val b = ByteArrayOutputStream().also { Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, "First line"))), "letter.odt", it) }.toByteArray()
        val f = saved(into(b, "content.xml", "<text:p[ >]", forms), "Sub Main\n ThisComponent.Text.String = \"All new\"\nEnd Sub\n", "letter.odt")
        open(f)
        until { has("In the box") || shown().any { it.named("In the box") } }
        tap("Go on")
        allow()
        until { has("All new") }
        tap("Undo")
        until { has("First line") }
    }
}

/** Writing and changing macros, and the save that keeps them. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class MacroEditTest : MacroTestBase() {
    private fun plain(name: String): File {
        val s = Sheet("One"); s.set(0, 0, "1")
        val f = File(File(ctx.filesDir, "p${System.nanoTime()}").also { it.mkdirs() }, name)
        f.outputStream().use { Formats.writeSheet(Workbook(mutableListOf(s)), name, it) }; return f
    }
    private fun show(f: File) { shot("macro") { SheetScreen(Uri.fromFile(f), {}) }; rule.mainClock.autoAdvance = false; until { has("A1") } }
    private fun menu() { tap("More actions"); tap("Macros…") }
    private fun macrosOf(f: File) = readMacros(f.readBytes())?.modules().orEmpty().filter { it.text.isNotBlank() }.associate { it.name to it.text.replace("\r\n", "\n") }
    private fun text(now: String, t: String) { until { has(now) }; write({ n -> n.named("Text of the macro") && n.words().any { now in it } }, t) }

    @Test fun thePersonWritesTheFirstMacroOfAFile() {
        val f = plain("own.ods"); show(f); menu()
        until { has("This file has no macros") }
        tap("Write a macro")
        text("Sub ", "Sub Fill\n ThisComponent.Sheets(0).getCellByPosition(0, 0).String = \"mine\"\nEnd Sub\n")
        tap("Back"); until { has("Fill") }
        tap("Run")
        // The person wrote it, so there is no question.
        cell("A1", "mine")
        assertFalse(has("run?"))
        tap("Save"); until { macrosOf(f).isNotEmpty() }
        assertTrue(macrosOf(f).values.single().startsWith("Sub Fill"))
        assertEquals("mine", Formats.readSheet(ctx, Uri.fromFile(f), f.name).sheets[0].raw(0, 0))
    }

    @Test fun aChangedMacroKeepsTheYesAndGoesIntoTheFile() {
        val f = sheets(writes); open(f); run(); allow(); cell("A1", "done")
        menu(); tap("Text of the macro")
        text("Sub Main", "Sub Main\n ThisComponent.Sheets(0).getCellByPosition(0, 0).String = \"again\"\nEnd Sub\n")
        tap("Back"); tap("Run"); cell("A1", "again")
        tap("Save"); until { "again" in macrosOf(f).values.single() }
    }

    @Test fun modulesAreMadeRenamedAndDeleted() {
        val f = sheets(writes); open(f); tap("Macros…")
        tap("New module"); tap("Back")
        until { has("Module2") }
        node { it.named("More actions: Module2") }.click(); tap("Rename")
        write({ "Module2" in it.words() }, "1 bad")
        assertTrue("a name starts with a letter", node { SemanticsActions.OnClick in it.config && "Rename" in it.words() }.config.contains(SemanticsProperties.Disabled))
        write({ "1 bad" in it.words() }, "Tools"); tap("Rename")
        until { has("Tools") && !has("Module2") }
        node { it.named("More actions: Module1") }.click(); tap("Delete")
        until { has("Delete the module “Module1”?") && shown().count { SemanticsActions.OnClick in it.config && "Delete" in it.words() } == 1 }
        node { SemanticsActions.OnClick in it.config && "Delete" in it.words() }.click()
        until { !has("Module1") }
        backOut()
        tap("Save"); until { macrosOf(f).keys == setOf("Tools") }
    }
    private fun backOut() { node { SemanticsActions.Dismiss in it.config }.config[SemanticsActions.Dismiss].action!!().let(::assertTrue); wait(8) }

    @Test fun aFileThatHoldsNoMacrosGetsANewOne() {
        val f = plain("own.xlsx"); show(f); menu(); tap("Write a macro")
        text("Sub ", "Sub Fill()\n  Range(\"A1\").Value = \"mine\"\nEnd Sub\n")
        tap("Back"); until { has("Fill") }; tap("Run"); cell("A1", "mine")
        tap("Save")
        // The name of the new file, and its ending.
        until { has("Save spreadsheet") && has(".xlsm") }
        assertFalse(has(".csv"))
        assertTrue("the old file stays as it was", macrosOf(f).isEmpty() && Formats.readSheet(ctx, Uri.fromFile(f), f.name).sheets[0].raw(0, 0) == "1")
    }

    @Test fun theSaveOfAFileKeepsChangedMacros() {
        val f = sheets(writes); val p = readMacros(f.readBytes())!!; val m = p.modules().last()
        val put = { os: java.io.OutputStream -> Formats.writeSheet(Formats.readSheet(ctx, Uri.fromFile(f), f.name), f.name, os) }
        assertEquals(WriteBack.Saved, ctx.writeBackChecked(Uri.fromFile(f), allowLoss = false, macros = p.change(m.library, m.name, "Sub Other\nEnd Sub\n")!!, write = put))
        assertEquals("Sub Other\nEnd Sub\n", macrosOf(f).values.single())
        assertEquals(WriteBack.Saved, ctx.writeBackChecked(Uri.fromFile(f), allowLoss = false, write = put))
        assertEquals("a save without a change keeps them", 1, macrosOf(f).size)
    }
}
