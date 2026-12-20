package io.github.kotchwane.arkitekturo

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The first launch's question: only the question (in French unless the phone is in Esperanto) and the two languages,
 *  French first; a tap chooses. */
@RunWith(AndroidJUnit4::class)
class LanguagePickTest {
    @get:Rule val rule = createComposeRule()

    private fun show(askInEsperanto: Boolean = false): MutableList<Boolean> {
        val picked = mutableListOf<Boolean>()
        rule.setContent { ArkitekturoTheme { LanguagePick(askInEsperanto) { picked.add(it) } } }
        return picked
    }

    private fun topOf(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test fun askedInFrench_frenchFirst() {
        val picked = show()
        rule.onNodeWithText("Choisissez votre langue").assertExists()
        rule.onAllNodesWithText("Elektu vian lingvon").assertCountEquals(0)
        assertTrue("French above Esperanto", topOf("Français (original)") < topOf("Esperanto"))
        rule.onNodeWithText("Esperanto").performClick()
        assertEquals(listOf(true), picked)
    }

    @Test fun esperantoPhone_askedInEsperanto_frenchStillFirst() {
        val picked = show(askInEsperanto = true)
        rule.onNodeWithText("Elektu vian lingvon").assertExists()
        rule.onAllNodesWithText("Choisissez votre langue").assertCountEquals(0)
        assertTrue("French above Esperanto", topOf("Français (original)") < topOf("Esperanto"))
        rule.onNodeWithText("Français (original)").performClick()
        assertEquals(listOf(false), picked)
    }

    @Test fun nothingElseToTap() {
        show()
        rule.onAllNodes(hasClickAction()).assertCountEquals(2)
    }
}
