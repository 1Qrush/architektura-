package io.github.kotchwane.arkitekturo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** On the first launch, French comes first only on a phone in French (the user, 2026-12-19); the question is in French
 *  unless the phone is in Esperanto (2026-12-20). */
class EsperantoFirstTest {
    @Test fun frenchPhone() = assertFalse(esperantoFirst("fr"))
    @Test fun anyOtherPhone() { for (l in listOf("en", "de", "eo", "pt", "zh")) assertTrue(l, esperantoFirst(l)) }
    @Test fun askedInFrench() { for (l in listOf("fr", "en", "de", "pt")) assertFalse(l, askInEsperanto(l)) }
    @Test fun askedInEsperanto() = assertTrue(askInEsperanto("eo"))
}
