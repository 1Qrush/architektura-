package io.github.kotchwane.arkitekturo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One French sentence of his, and the characters of the Esperanto paragraph that render it. */
class Sentence(val start: Int, val end: Int, val french: String)

/** His French behind an article shown in Esperanto: by paragraph (block index) and by note (number). */
class Original(val blocks: Map<Int, List<Sentence>>, val notes: Map<Int, List<Sentence>>) {
    /** The French of what is at [offset] in block [block] (or, with [note], in that note). */
    fun at(offset: Int, block: Int? = null, note: Int? = null): String? =
        (if (note != null) notes[note] else blocks[block])?.firstOrNull { offset >= it.start && offset < it.end }?.french
}

/**
 * The articles translated into Esperanto (all of them): assets/eo/articles/<id>.json, built by pipeline/eo_article.py
 * from the reviewed translation (pipeline/eo/). In Esperanto, such an article shows translated, and a long press on
 * a sentence shows his French ([Original]); an article without one would stay French.
 */
object Esperanto {
    private var ids: Set<Int> = emptySet()

    fun init(context: Context) {
        ids = runCatching { context.assets.list("eo/articles").orEmpty().mapNotNull { it.removeSuffix(".json").toIntOrNull() }.toSet() }.getOrDefault(emptySet())
    }

    fun has(id: Int) = id in ids

    /** [article] with its text and notes in Esperanto, or null when it has no translation. */
    fun article(context: Context, article: Article): Article? {
        if (!has(article.id)) return null
        val o = runCatching { JSONObject(context.assets.open("eo/articles/${article.id}.json").bufferedReader().use { it.readText() }) }.getOrNull() ?: return null
        val blocks = Dictionary.parseBlocks(o.getJSONArray("blocks"))
        // the translation must keep his blocks one for one (the drawings at their places)
        if (blocks.size != article.blocks.size) return null
        val fr = o.getJSONObject("fr")
        // his French of each sentence: a range of his paragraph (or note) without its note calls, not a copy
        fun plain(spans: List<Span>?) = spans.orEmpty().filter { it.note == null }.joinToString("") { it.text }
        val frBlocks = article.blocks.map { b -> plain(when (b) { is Block.Paragraph -> b.spans; is Block.Heading -> b.spans; else -> null }) }
        val frNotes = article.notes.map { plain(it) }
        fun sentences(m: JSONObject, his: (Int) -> String?): Map<Int, List<Sentence>> = m.keys().asSequence().associate { k ->
            val a = m.getJSONArray(k)
            val t = his(k.toInt()).orEmpty()
            k.toInt() to List(a.length()) { i ->
                a.getJSONArray(i).let { Sentence(it.getInt(0), it.getInt(1), t.substring(it.getInt(2).coerceIn(0, t.length), it.getInt(3).coerceIn(0, t.length))) }
            }
        }
        // its title: already the Esperanto one, from the dictionary read in Esperanto (eo.db)
        return article.copy(
            blocks = blocks, notes = Dictionary.parseNotes(o.getJSONArray("notes")),
            original = Original(sentences(fr.getJSONObject("blocks")) { frBlocks.getOrNull(it) }, sentences(fr.getJSONObject("notes")) { frNotes.getOrNull(it - 1) }),
        )
    }
}
