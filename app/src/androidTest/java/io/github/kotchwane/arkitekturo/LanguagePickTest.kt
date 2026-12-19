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

/** The first launch's question: only the question and the two languages, in the phone's order; a tap chooses. */
@RunWith(AndroidJUnit4::class)
class LanguagePickTest {
    @get:Rule val rule = createComposeRule()

    private fun show(esperantoFirst: Boolean): MutableList<Boolean> {
        val picked = mutableListOf<Boolean>()
        rule.setContent { ArkitekturoTheme { LanguagePick(esperantoFirst) { picked.add(it) } } }
        return picked
    }

    private fun topOf(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test fun otherPhone_esperantoFirstAndAsksInEsperanto() {
        val picked = show(esperantoFirst = true)
        rule.onNodeWithText("Elektu vian lingvon").assertExists()
        rule.onAllNodesWithText("Choisissez votre langue").assertCountEquals(0)
        assertTrue("Esperanto above French", topOf("Esperanto") < topOf("Français (original)"))
        rule.onNodeWithText("Esperanto").performClick()
        assertEquals(listOf(true), picked)
    }

    @Test fun frenchPhone_frenchFirstAndAsksInFrench() {
        val picked = show(esperantoFirst = false)
        rule.onNodeWithText("Choisissez votre langue").assertExists()
        assertTrue("French above Esperanto", topOf("Français (original)") < topOf("Esperanto"))
        rule.onNodeWithText("Français (original)").performClick()
        assertEquals(listOf(false), picked)
    }

    @Test fun nothingElseToTap() {
        show(esperantoFirst = true)
        rule.onAllNodes(hasClickAction()).assertCountEquals(2)
    }
}
