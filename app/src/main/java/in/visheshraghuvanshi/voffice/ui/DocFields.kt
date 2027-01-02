package `in`.visheshraghuvanshi.voffice.ui

import documents.core.DocFieldFacts
import documents.core.DocFieldsEnd
import documents.core.docUpdateFields
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import `in`.visheshraghuvanshi.voffice.office.pagesOf
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** What only the app knows, for the fields of a document (the core makes their texts). */
private fun facts(file: String, now: LocalDateTime, where: Locale, pages: List<Int>) = DocFieldFacts(
    now = now.toEpochSecond(ZoneOffset.UTC), file = file, pages = pages.map { it.toUInt() }, count = (pages.maxOrNull() ?: 0).toUInt(),
    shortDate = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(where)), shortTime = now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(where)),
    months = Month.entries.map { it.getDisplayName(TextStyle.FULL, where) }, days = DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL, where) },
    shortMonths = Month.entries.map { it.getDisplayName(TextStyle.SHORT, where) }, shortDays = DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, where) })

/** "Update fields": the dates, pages, references, numbers of figures and the calculations in tables. Away from the screen. */
internal fun updateFields(m: DocModel, file: String, now: LocalDateTime = LocalDateTime.now(), where: Locale = Locale.getDefault()): DocFieldsEnd {
    val at = Docx.pagesOf(m); val sent = java.util.IdentityHashMap<Any, Boolean>().also { l -> RustDoc.sent(m).forEach { l[it] = true } }
    val pages = m.paras.indices.filter { sent[m.paras[it]] == true }.map { at.getOrElse(it) { 1 } }
    return docUpdateFields(RustDoc.data(m), facts(file, now, where, pages).copy(count = (at.maxOrNull() ?: 0).toUInt()), false)
}

/** The document with the dates and times of now, as Word shows them when a file opens. That is no change to save. */
internal fun newDates(m: DocModel, file: String, now: LocalDateTime = LocalDateTime.now(), where: Locale = Locale.getDefault()): DocModel {
    if (m.kept?.hasDates() != true) return m
    val new = docUpdateFields(RustDoc.data(m), facts(file, now, where, emptyList()), true).doc ?: return m
    return RustDoc.model(new).also { it.damaged = m.damaged }
}
