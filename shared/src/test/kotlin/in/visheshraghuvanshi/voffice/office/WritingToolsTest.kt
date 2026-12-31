package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Grammar and Thesaurus on a document: what is found, and what the document holds after a tap. Written before the code. */
class WritingToolsTest {
    private fun doc(vararg texts: String) = DocModel(texts.map { Para(PStyle.BODY, it) })
    private fun check(m: DocModel, language: String = "en") = RustDoc.grammar(RustDoc.CheckText(m), language)

    @Test fun aProblemSaysItsParagraphAndItsWords() {
        val m = doc("All is well here.", "He go to school every day.", "This is a apple.")
        m.paras.add(1, Para().apply { table = TableData(listOf(listOf("He go", "home"))) })
        val v = check(m)
        assertEquals(listOf(2, 3), v.map { it.para })
        assertEquals(listOf("He ", "go", " to school every day."), v[0].run { listOf(before, fault, after) })
        assertEquals(listOf("goes"), v[0].labels)
        assertTrue(v[0].message.isNotBlank())
    }

    @Test fun theTextSaysTheLanguage() {
        assertEquals(1, check(doc("The boys was late for the school."), "hi").size)
        assertTrue(check(doc("Das ist ein Haus, und die Kinder sind in der Schule."), "en").isEmpty())
    }

    /** One tap repairs the text and keeps the format of the words around it; one Undo takes it back. */
    @Test fun aFixKeepsTheFormatAndIsOneUndoStep() {
        val m = DocModel(listOf(Para(runs = listOf(Run("He "), Run("go", b = true), Run(" home.")))))
        val h = DocHistory(m)
        val issue = check(m).single()
        assertTrue(m.fix(issue, 0)); h.record()
        assertEquals("He goes home.", m.paras[0].text)
        assertTrue(Runs.allHave(m.paras[0].runs, 3, 7, 0))
        assertFalse(Runs.allHave(m.paras[0].runs, 0, 2, 0))
        assertTrue(check(m).isEmpty())
        assertTrue(h.undo()); assertEquals("He go home.", m.paras[0].text)
        assertFalse(h.canUndo)
    }

    /** A second tap, or a tap after the text changed, must not write in a wrong place. */
    @Test fun aFixForOldTextDoesNothing() {
        val m = doc("He go home. This is a apple.")
        val (first, second) = check(m)
        assertTrue(m.fix(second, 0)); assertEquals("He go home. This is an apple.", m.paras[0].text)
        assertFalse(m.fix(second, 0)); assertFalse(m.fix(first, 0)); assertFalse(m.fix(first, 9))
        assertEquals("He go home. This is an apple.", m.paras[0].text)
        m.paras.clear(); assertFalse(m.fix(first, 0))
    }

    @Test fun trackChangesMarksAFix() {
        val m = doc("He go home."); m.trackChanges = true
        assertTrue(m.fix(check(m).single(), 0))
        assertTrue(m.hasRevisions)
        assertEquals("He goes home.", m.accepted().paras[0].text)
        m.resolveChanges(false); assertEquals("He go home.", m.paras[0].text)
    }

    @Test fun deletedTextIsNotChecked() {
        val m = DocModel(listOf(Para(runs = listOf(Run("He "), Run("goes", rev = 2), Run("go", rev = 1), Run(" home.")))))
        val i = check(m).single()
        assertEquals(listOf("He ", "go", " home."), listOf(i.before, i.fault, i.after))
        m.trackChanges = true
        assertTrue(m.fix(i, 0)); assertEquals("He goes home.", m.accepted().paras[0].text)
        assertTrue(check(DocModel(listOf(Para(runs = listOf(Run("He "), Run("have ", rev = 2), Run("has a car.")))))).isEmpty())
    }

    @Test fun thesaurusGivesTheWordsByMeaning() {
        val v = RustDoc.thesaurus("bank")
        assertTrue("$v", v.size > 1 && v.all { it.words.isNotEmpty() })
        assertTrue(v.any { it.kind == RustDoc.WordKind.NOUN } && v.any { it.kind == RustDoc.WordKind.VERB })
        assertTrue(RustDoc.thesaurus("walked").any { "strolled" in it.words })
        assertTrue(RustDoc.thesaurus("notawordxyz").isEmpty()); assertTrue(RustDoc.thesaurus("").isEmpty())
    }

    /** The word under the caret, or the selected word without its spaces; the pick also repairs "a" and "an". */
    @Test fun aSynonymTakesThePlaceOfTheWord() {
        val m = DocModel(listOf(Para(runs = listOf(Run("It was a "), Run("big", i = true), Run(" day.")))))
        val p = m.paras[0]
        assertEquals("big", p.text.substring(RustDoc.wordAt(p.text, 10, 10)))
        assertEquals("big", p.text.substring(RustDoc.wordAt(p.text, 13, 8)))
        val at = m.putSynonym(p, RustDoc.wordAt(p.text, 10, 10), "enormous")
        assertEquals("It was an enormous day.", p.text); assertEquals("It was an enormous".length, at)
        assertTrue(Runs.allHave(p.runs, 10, 18, 1))
        assertFalse(Runs.allHave(p.runs, 0, 8, 1))
    }

    @Test fun trackChangesMarksASynonym() {
        val m = doc("A big day."); m.trackChanges = true
        m.putSynonym(m.paras[0], 2 until 5, "large")
        assertEquals("A large day.", m.accepted().paras[0].text)
        m.resolveChanges(false); assertEquals("A big day.", m.paras[0].text)
    }

    /** With no word at the caret the pick goes in at the caret. */
    @Test fun aSynonymWithNoWordGoesInAtTheCaret() {
        val m = doc("")
        val r = RustDoc.wordAt("", 0, 0); assertTrue(r.isEmpty())
        m.putSynonym(m.paras[0], r, "large"); assertEquals("large", m.paras[0].text)
    }
}
