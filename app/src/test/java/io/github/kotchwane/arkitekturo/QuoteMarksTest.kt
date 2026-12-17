package io.github.kotchwane.arkitekturo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuoteMarksTest {
    private val m = QuoteMarks.MARK.length
    private fun quote(text: String, eoText: String? = null) = Quote(false, 0, text, latin = true, fr = "fr", eo = "eo", eoText = eoText)

    // « … paulus vocor7. » : the mark goes past the note call
    private val spans = listOf(Span("Il dit : « gofridus me fecit. paulus vocor"), Span("7", note = 7), Span(". » Puis."))

    @Test fun markAfterNoteCall() {
        val q = QuoteMarks.of(spans, listOf(quote("paulus vocor")), eo = false)!!
        val at = spans.joinToString("") { it.text }.indexOf("vocor7") + "vocor7".length
        assertEquals(at - 1, q.shown(at - 1))   // the note call stays before the mark
        assertEquals(at + m, q.shown(at))       // the period after it
        assertEquals(at, q.original(at + 1))    // a touch on the mark
    }

    @Test fun guillemetRightAfterQuote() {
        val s = listOf(Span("« hac visa luce » dit-il."))
        val q = QuoteMarks.of(s, listOf(quote("hac visa luce")), eo = false)!!
        val end = s[0].text.indexOf("»") + 1
        assertEquals(end - 1, q.shown(end - 1))      // before the mark
        assertEquals(end + m, q.shown(end))          // after it
        assertEquals(end, q.original(end + 2))       // a touch on the mark: the end of the quote
        assertEquals(end + 3, q.original(end + 3 + m))
    }

    @Test fun oldFrenchHasNoMarkInFrench() {
        val s = listOf(Span("Et ses busines, et ses cors."))
        assertNull(QuoteMarks.of(s, listOf(Quote(false, 0, "et ses cors", latin = false, fr = "", eo = "eo")), eo = false))
        assertEquals(true, QuoteMarks.of(s, listOf(Quote(false, 0, "et ses cors", latin = false, fr = "", eo = "eo")), eo = true) != null)
    }

    @Test fun esperantoAnchor() {
        val s = listOf(Span("« Sed nunc non erat his locus… »"))
        assertNull(QuoteMarks.of(s, listOf(quote("non erat bis locus…")), eo = true))
        assertEquals(true, QuoteMarks.of(s, listOf(quote("non erat bis locus…", eoText = "t his locus…")), eo = true) != null)
    }

    @Test fun noteAndTranslationMarksOfDifferentLengths() {
        val s = listOf(Span("La ĥortribuno de Alby: « hac visa luce » dit-il."))
        val t = s[0].text
        val note = TranslatorNote(false, 0, "ĥortribuno", eo = true, body = "…")
        val q = QuoteMarks.of(s, listOf(quote("hac visa luce"), note), eo = true)!!
        val afterWord = t.indexOf("ĥortribuno") + "ĥortribuno".length
        val afterQuote = t.indexOf("»") + 1
        val rim = "\u2009rim.".length
        assertEquals(afterWord, q.shown(afterWord - 1) + 1)          // before the first mark
        assertEquals(afterWord + rim, q.shown(afterWord))
        assertEquals(afterQuote + rim + m, q.shown(afterQuote))
        assertEquals(afterQuote, q.original(afterQuote + rim + 1))     // on the second mark
        assertEquals(afterQuote + 2, q.original(afterQuote + rim + m + 2))
        // in French, the Esperanto note is not shown
        assertEquals(afterQuote + m, QuoteMarks.of(s, listOf(quote("hac visa luce"), note), eo = false)!!.shown(afterQuote))
    }
}
