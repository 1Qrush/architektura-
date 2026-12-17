package io.github.kotchwane.arkitekturo

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import org.json.JSONObject

/**
 * A translation of one of his quotes, ours, not his: the Latin into French and Esperanto, the Old French into
 * Esperanto (assets/quotes.json, from perso/quotes by pipeline/build_quotes.py). [text] is the quote as printed, or
 * its end when it is long: it says where the mark goes. [eoText]: the same in the Esperanto article, when it differs
 * there (his glosses in brackets translated, a misprint corrected).
 */
data class Quote(val note: Boolean, val index: Int, val text: String, val latin: Boolean, val fr: String, val eo: String, val eoText: String? = null) {
    /** In the language shown, or null when nothing is added there (Old French, read as printed in French). */
    fun translation(eo: Boolean): String? = if (eo) this.eo else fr.ifEmpty { null }
}

object Quotes {
    @Volatile private var all: Map<Int, List<Quote>>? = null

    fun of(context: Context, article: Int): List<Quote> = (all ?: synchronized(this) {
        all ?: read(context).also { all = it }
    })[article].orEmpty()

    private fun read(context: Context): Map<Int, List<Quote>> = runCatching {
        val o = JSONObject(context.assets.open("quotes.json").bufferedReader().use { it.readText() })
        buildMap {
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                put(k.toInt(), List(a.length()) { i ->
                    val q = a.getJSONObject(i)
                    Quote(q.getString("k") == "n", q.getInt("i"), q.getString("q"), q.getString("l") == "la", q.optString("fr"), q.getString("eo"), q.optString("qe").ifEmpty { null })
                })
            }
        }
    }.getOrDefault(emptyMap())
}

/**
 * The "trad." marks of a paragraph or a note: after each quote translated, in the text shown. Everything else knows
 * the text without them (places, search, letters, his French under a long press): [shown] and [original] move an
 * offset across them.
 */
class QuoteMarks private constructor(private val at: List<Pair<Int, Quote>>) {
    /** An offset in the text without the marks, in the text shown. */
    fun shown(o: Int): Int = o + MARK.length * at.count { it.first <= o }

    /** An offset in the text shown (a touch), in the text without the marks; on a mark, the end of its quote. */
    fun original(s: Int): Int {
        var passed = 0
        for ((k, m) in at.withIndex()) {
            val start = m.first + k * MARK.length
            if (s < start) break
            if (s < start + MARK.length) return m.first
            passed++
        }
        return s - passed * MARK.length
    }

    fun insert(text: AnnotatedString, eo: Boolean, accent: Color, onTap: (Quote) -> Unit): AnnotatedString = buildAnnotatedString {
        var from = 0
        for ((p, q) in at) {
            if (p > text.length) break
            append(text.subSequence(from, p))
            val style = SpanStyle(color = accent, fontStyle = FontStyle.Normal, baselineShift = BaselineShift.Superscript, fontSize = 0.7.em)
            withLink(LinkAnnotation.Clickable("q$p", TextLinkStyles(style)) { onTap(q) }) { withStyle(style) { append(MARK) } }
            from = p
        }
        append(text.subSequence(from, text.length))
    }

    companion object {
        /** a thin space, then the mark */
        const val MARK = "\u2009trad."

        /**
         * The marks of [quotes] in a paragraph of these spans: each after its quote (found in the text without the
         * note calls, as given), past a note call or a closing guillemet that follows it. Null when there are none.
         */
        fun of(spans: List<Span>, quotes: List<Quote>, eo: Boolean): QuoteMarks? {
            val shown = quotes.filter { it.translation(eo) != null }
            if (shown.isEmpty()) return null
            val full = StringBuilder(); val plain = StringBuilder(); val toFull = ArrayList<Int>()
            val isCall = BooleanArray(spans.sumOf { it.text.length })
            for (s in spans) {
                if (s.note != null) { for (c in s.text.indices) isCall[full.length + c] = true }
                else s.text.forEachIndexed { c, ch -> plain.append(ch); toFull.add(full.length + c) }
                full.append(s.text)
            }
            val at = shown.mapNotNull { q ->
                val t = (if (eo) q.eoText else null) ?: q.text
                val i = plain.indexOf(t).takeIf { it >= 0 } ?: return@mapNotNull null
                var end = toFull[i + t.length - 1] + 1
                while (true) {
                    end = when {
                        end < full.length && isCall[end] -> end + 1
                        end < full.length && full[end] in "»”\"" -> end + 1
                        end + 1 < full.length && full[end] in " \u00a0\u202f" && full[end + 1] in "»”" -> end + 2
                        else -> break
                    }
                }
                end to q
            }.sortedBy { it.first }
            return if (at.isEmpty()) null else QuoteMarks(at)
        }
    }
}
