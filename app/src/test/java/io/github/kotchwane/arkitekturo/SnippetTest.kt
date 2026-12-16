package io.github.kotchwane.arkitekturo

import org.junit.Assert.assertNull
import org.junit.Test

/** The snippets cut by the app, now that the search index keeps no copy of the text. */
class SnippetTest {
    private val abaque = "ABAQUE, s. m. (tailloir.) Tablette qui couronne le chapiteau de la colonne. Ce membre d’architecture " +
        "joue un grand rôle dans les constructions du moyen âge ; le chapiteau recevant directement les naissances des arcs, " +
        "forme un encorbellement destiné à équilibrer le porte-à-faux du sommier sur la colonne.\n"

    @Test fun marksTheWordsAndCuts() {
        val s = Dictionary.snippetOf(abaque, listOf("chapiteau", "colonne"))!!
        assert(s.startsWith("…qui couronne le «chapiteau» de la «colonne». Ce membre") && s.endsWith("…")) { s }
    }

    @Test fun lastWordIsAPrefixAndAccentsDoNotCount() {
        val s = Dictionary.snippetOf(abaque, listOf("moyen", "age"))!!
        assert("«moyen» «âge»" in s) { s }
        assert("«constructions»" in Dictionary.snippetOf(abaque, listOf("construc"))!!)
    }

    @Test fun esperantoLettersFoldToTheirBase() {
        val eo = "La kapitelo ricevas rekte la ekirojn de la arkoj; ĉiu abako estas pli larĝa ol ĝi.\n"
        assert("«ĉiu»" in Dictionary.snippetOf(eo, listOf("ciu"))!!)
    }

    @Test fun nothingFound() = assertNull(Dictionary.snippetOf(abaque, listOf("ogive")))
}
