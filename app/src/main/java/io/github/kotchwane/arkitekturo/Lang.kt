package io.github.kotchwane.arkitekturo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The app's language: French (as written), English or Esperanto, chosen in Settings. In Esperanto, everything is in Esperanto
 * but the names of places and buildings, the figure numbers and the titles of the books he cites: the app's own words
 * (here), and his articles, their titles, captions, openings and the places' sentences, from the translation
 * ([Esperanto], and eo.db read by [Dictionary]).
 *
 * The translations are in assets/eo.tsv, one line per French text: the French exactly as the code or the data
 * writes it, a tab, its Esperanto. A text missing there shows in French ([missing] lists them, for the tests).
 */
object Lang {
    var language by mutableStateOf("fr")
        private set
    val eo: Boolean get() = language == "eo"
    val en: Boolean get() = language == "en"
    private var esperantoTable: Map<String, String> = emptyMap()
    private var englishTable: Map<String, String> = emptyMap()
    private fun prefs(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun load(context: Context) {
        language = prefs(context).getString("language", null)
            ?: if (prefs(context).getBoolean("eo", false)) "eo" else "fr"
        if (esperantoTable.isEmpty()) esperantoTable = read(context, "eo.tsv")
        if (englishTable.isEmpty()) englishTable = read(context, "en.tsv")
    }

    fun setEo(context: Context, on: Boolean) {
        setLanguage(context, if (on) "eo" else "fr")
    }

    fun setLanguage(context: Context, value: String) {
        if (value !in setOf("fr", "en", "eo")) return
        if (esperantoTable.isEmpty()) esperantoTable = read(context, "eo.tsv")
        if (englishTable.isEmpty()) englishTable = read(context, "en.tsv")
        language = value
        prefs(context).edit().putString("language", value).putBoolean("eo", value == "eo").apply()
    }

    /** The Esperanto of [fr], or null: for the 3D page, which asks for its own words. */
    fun esperanto(fr: String): String? = esperantoTable[fr]

    /** The English of [fr], or null: for the 3D page, which asks for its own words. */
    fun english(fr: String): String? = englishTable[fr]

    /** French texts asked for in Esperanto and not in the table (since the start). */
    val missing = mutableSetOf<String>()

    fun tr(fr: String): String {
        val table = if (eo) esperantoTable else if (en) englishTable else return fr
        return table[fr] ?: fr.also { if (fr.isNotBlank()) missing.add(fr) }
    }

    private fun read(context: Context, file: String): Map<String, String> = runCatching {
        context.assets.open(file).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { l ->
                val tab = l.indexOf('\t'); if (tab < 0) null else l.substring(0, tab) to l.substring(tab + 1).replace("\\n", "\n")
            }.toMap()
        }
    }.getOrDefault(emptyMap())
}

/** [fr] in the chosen language. Read in composition, so a change of language redraws what shows it. */
fun tr(fr: String): String = Lang.tr(fr)

/** A template ("Tome %s", "%d dessins") in the chosen language, then filled. */
fun tr(fr: String, vararg args: Any): String = Lang.tr(fr).format(*args)

/** "1 dessin" / "%d dessins", in the chosen language: [one] for 1, [many] (with %d) otherwise. */
fun count(n: Int, one: String, many: String): String = if (n == 1) tr(one) else tr(many, n)
