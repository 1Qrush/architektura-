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

/** What we add to his text, behind a small mark: a translation of a quote, or a translator's note. */
sealed interface Added {
    /** In a footnote ([index] its number - 1), or in a paragraph ([index] the block's) */
    val note: Boolean
    val index: Int
    /** The text it follows in the text shown, or null when it is not shown in that language */
    fun anchor(eo: Boolean): String?
    /** The mark, after a narrow no-break space (it stays on the line of its word) */
    fun mark(eo: Boolean): String
}

/**
 * A translation of one of his quotes, ours, not his: the Latin into French and Esperanto, the Old French into
 * Esperanto (assets/quotes.json, from perso/quotes by pipeline/build_quotes.py). [text] is the quote as printed, or
 * its end when it is long: it says where the mark goes. [eoText]: the same in the Esperanto article, when it differs
 * there (his glosses in brackets translated, a misprint corrected). [noteFr], [noteEo]: the translator's note under
 * it (a misprint read otherwise, a doubtful reading), if any.
 */
data class Quote(
    override val note: Boolean, override val index: Int, val text: String, val latin: Boolean, val fr: String, val eo: String,
    val eoText: String? = null, val noteFr: String? = null, val noteEo: String? = null,
) : Added {
    /** In the language shown, or null when nothing is added there (Old French, read as printed in French). */
    fun translation(eo: Boolean): String? = if (eo) this.eo else fr.ifEmpty { null }
    fun translatorNote(eo: Boolean): String? = if (eo) noteEo else noteFr
    override fun anchor(eo: Boolean): String? = if (translation(eo) == null) null else (if (eo) eoText else null) ?: text
    override fun mark(eo: Boolean) = TRAD
}

/** A translator's note on a word of the translation (why this word): in its language only, after [text]. */
data class TranslatorNote(override val note: Boolean, override val index: Int, val text: String, val eo: Boolean, val body: String) : Added {
    override fun anchor(eo: Boolean): String? = text.takeIf { eo == this.eo }
    override fun mark(eo: Boolean) = if (eo) "\u202Frim." else "\u202FN.d.T."
}

private const val TRAD = "\u202Ftrad."

object Quotes {
    @Volatile private var all: Map<Int, List<Added>>? = null

    /** His quotes translated and our notes in this article */
    fun of(context: Context, article: Int): List<Added> = (all ?: synchronized(this) {
        all ?: read(context).also { all = it }
    })[article].orEmpty()

    private fun json(context: Context, name: String) = runCatching { JSONObject(context.assets.open(name).bufferedReader().use { it.readText() }) }.getOrNull()

    private fun read(context: Context): Map<Int, List<Added>> {
        val out = HashMap<Int, MutableList<Added>>()
        json(context, "quotes.json")?.let { o ->
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                out.getOrPut(k.toInt()) { mutableListOf() } += List(a.length()) { i ->
                    val q = a.getJSONObject(i)
                    Quote(q.getString("k") == "n", q.getInt("i"), q.getString("q"), q.getString("l") == "la", q.optString("fr"), q.getString("eo"),
                        q.optString("qe").ifEmpty { null }, q.optString("nfr").ifEmpty { null }, q.optString("neo").ifEmpty { null })
                }
            }
        }
        json(context, "notes.json")?.let { o ->
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                out.getOrPut(k.toInt()) { mutableListOf() } += List(a.length()) { i ->
                    val n = a.getJSONObject(i)
                    TranslatorNote(n.getString("k") == "n", n.getInt("i"), n.getString("q"), n.getString("l") == "eo", n.getString("t"))
                }
            }
        }
        return out
    }
}

/** A note's text: *words* in italics */
fun noteText(t: String): AnnotatedString = buildAnnotatedString {
    t.split('*').forEachIndexed { k, part -> if (k % 2 == 1) withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(part) } else append(part) }
}

/**
 * The marks of a paragraph or a note ("trad.", "rim."): after each quote translated and each word with a note, in
 * the text shown. Everything else knows the text without them (places, search, letters, his French under a long
 * press): [shown] and [original] move an offset across them.
 */
class QuoteMarks private constructor(private val at: List<Triple<Int, String, Added>>) {
    /** An offset in the text without the marks, in the text shown. */
    fun shown(o: Int): Int = o + at.sumOf { (p, m, _) -> if (p <= o) m.length else 0 }

    /** An offset in the text shown (a touch), in the text without the marks; on a mark, where it is. */
    fun original(s: Int): Int {
        var passed = 0
        for ((p, m, _) in at) {
            val start = p + passed
            if (s < start) break
            if (s < start + m.length) return p
            passed += m.length
        }
        return s - passed
    }

    fun insert(text: AnnotatedString, accent: Color, onTap: (Added) -> Unit): AnnotatedString = buildAnnotatedString {
        var from = 0
        for ((p, m, q) in at) {
            if (p > text.length) break
            append(text.subSequence(from, p))
            val style = SpanStyle(color = accent, fontStyle = FontStyle.Normal, baselineShift = BaselineShift.Superscript, fontSize = 0.7.em)
            withLink(LinkAnnotation.Clickable("q$p-$length", TextLinkStyles(style)) { onTap(q) }) { withStyle(style) { append(m) } }
            from = p
        }
        append(text.subSequence(from, text.length))
    }

    companion object {
        /** The mark of a translation, for the tests */
        const val MARK = TRAD

        /**
         * The marks of [items] in a paragraph of these spans: each after its text (found in the text without the
         * note calls, as given), past a note call or a closing guillemet that follows it. Null when there are none.
         */
        fun of(spans: List<Span>, items: List<Added>, eo: Boolean): QuoteMarks? {
            val shown = items.filter { it.anchor(eo) != null }
            if (shown.isEmpty()) return null
            val full = StringBuilder(); val plain = StringBuilder(); val toFull = ArrayList<Int>()
            val isCall = BooleanArray(spans.sumOf { it.text.length })
            for (s in spans) {
                if (s.note != null) { for (c in s.text.indices) isCall[full.length + c] = true }
                else s.text.forEachIndexed { c, ch -> plain.append(ch); toFull.add(full.length + c) }
                full.append(s.text)
            }
            val at = shown.mapNotNull { q ->
                val t = q.anchor(eo)!!
                val i = plain.indexOf(t).takeIf { it >= 0 } ?: return@mapNotNull null
                var end = toFull[i + t.length - 1] + 1
                if (q is Quote) while (true) {
                    end = when {
                        end < full.length && isCall[end] -> end + 1
                        end < full.length && full[end] in "»”\"" -> end + 1
                        end + 1 < full.length && full[end] in " \u00a0\u202f" && full[end + 1] in "»”" -> end + 2
                        else -> break
                    }
                }
                Triple(end, q.mark(eo), q)
            }.sortedBy { it.first }
            return if (at.isEmpty()) null else QuoteMarks(at)
        }
    }
}
