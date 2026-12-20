package io.github.kotchwane.arkitekturo

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The app's language: French (as written) or Esperanto, asked on the first launch ([LanguagePick]) and changed in
 * À propos or in Android's "App languages" (res/xml/locales_config.xml). In Esperanto, everything is in Esperanto
 * but the names of places and buildings, the figure numbers and the titles of the books he cites: the app's own words
 * (here), and his articles, their titles, captions, openings and the places' sentences, from the translation
 * ([Esperanto], and eo.db read by [Dictionary]).
 *
 * The translations are in assets/eo.tsv, one line per French text: the French exactly as the code or the data
 * writes it, a tab, its Esperanto. A text missing there shows in French ([missing] lists them, for the tests).
 */
object Lang {
    var eo by mutableStateOf(false)
        private set
    private var table: Map<String, String> = emptyMap()
    private fun prefs(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    /** The first launch after a fresh install: the language not chosen yet ([LanguagePick] asks). */
    var asking by mutableStateOf(false)
        private set

    fun load(context: Context) {
        val p = prefs(context)
        val system = systemChoice(context)
        when {
            system != null -> p.edit().putBoolean("eo", system).apply()  // chosen in Android's "App languages"
            !p.contains("eo") && freshInstall(context) -> asking = true
            // an update from a version that didn't ask: French, as before
            !p.contains("eo") -> p.edit().putBoolean("eo", false).apply()
        }
        eo = system ?: p.getBoolean("eo", false)
        if (table.isEmpty()) table = read(context)
    }

    fun setEo(context: Context, on: Boolean) {
        if (table.isEmpty()) table = read(context)
        eo = on; asking = false
        prefs(context).edit().putBoolean("eo", on).apply()
        // the same choice in Android's "App languages" (13 and later), so the two agree
        if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java)?.applicationLocales =
            LocaleList.forLanguageTags(if (on) "eo" else "fr")
    }

    /** Android's "App languages" changed while the app ran (the activity takes locale changes itself). */
    fun syncSystem(context: Context) {
        systemChoice(context)?.let { if (it != eo || asking) setEo(context, it) }
    }

    /** The language chosen for the app in Android's settings (13 and later): true for Esperanto, null when none. */
    private fun systemChoice(context: Context): Boolean? {
        if (Build.VERSION.SDK_INT < 33) return null
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return null
        return when (if (locales.isEmpty) null else locales[0].language) { "eo" -> true; "fr" -> false; else -> null }
    }

    private fun freshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)

    /** The phone's own language (not the app's). */
    fun phoneLanguage(): String = Resources.getSystem().configuration.locales[0].language

    /** The Esperanto of [fr], or null: for the 3D page, which asks for its own words. */
    fun esperanto(fr: String): String? = table[fr]

    /** French texts asked for in Esperanto and not in the table (since the start). */
    val missing = mutableSetOf<String>()

    fun tr(fr: String): String {
        if (!eo) return fr
        return table[fr] ?: fr.also { if (fr.isNotBlank()) missing.add(fr) }
    }

    private fun read(context: Context): Map<String, String> = runCatching {
        context.assets.open("eo.tsv").bufferedReader().useLines { lines ->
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

/** Which language comes first on the first launch: French on a phone in French, Esperanto on any other (an
 *  Esperantist's phone is seldom set to Esperanto). */
fun esperantoFirst(phoneLanguage: String): Boolean = phoneLanguage != "fr"

/** The language of the first launch's question: Esperanto only on a phone set to Esperanto, French otherwise (the
 *  user, 2026-12-20). Stock Android doesn't offer Esperanto as the phone's language; some other systems do. */
fun askInEsperanto(phoneLanguage: String): Boolean = phoneLanguage == "eo"
