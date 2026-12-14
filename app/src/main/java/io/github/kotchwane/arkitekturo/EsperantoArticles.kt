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
 * The articles translated into Esperanto: assets/eo/articles/<id>.json, built by pipeline/eo_article.py from the
 * reviewed translation (pipeline/eo/). In Esperanto, such an article shows translated; the others stay French.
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
        fun sentences(m: JSONObject): Map<Int, List<Sentence>> = m.keys().asSequence().associate { k ->
            val a = m.getJSONArray(k)
            k.toInt() to List(a.length()) { i -> a.getJSONArray(i).let { Sentence(it.getInt(0), it.getInt(1), it.getString(2)) } }
        }
        // its title: the headword that opens the translation (KATEDRALO → Katedralo)
        val head = blocks.firstNotNullOfOrNull { b -> when (b) { is Block.Paragraph -> b.spans; is Block.Heading -> b.spans; else -> null } }
            ?.firstOrNull { it.bold }?.text?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() }
        return article.copy(
            title = head?.lowercase()?.replaceFirstChar { it.uppercase() } ?: article.title,
            blocks = blocks, notes = Dictionary.parseNotes(o.getJSONArray("notes")),
            original = Original(sentences(fr.getJSONObject("blocks")), sentences(fr.getJSONObject("notes"))),
        )
    }
}
