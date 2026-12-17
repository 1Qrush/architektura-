package io.github.kotchwane.arkitekturo

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The search must not send the list back to its top. Fixed, and back, four times (2026-12-11, 12-12, 12-17 twice).
 * In Articles, a letter chosen (the list far down), then the search field tapped and words typed: the list slid back
 * up to the title, when the keyboard opened, or at each letter typed. Watched frame by frame, as the eye would see it.
 */
@RunWith(AndroidJUnit4::class)
class SearchStaysTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun french() {
        rule.runOnUiThread { Lang.setEo(rule.activity, false) }
        // the dictionary is copied out of the APK on the first launch: slow
        rule.waitUntil(60_000) { rule.onAllNodes(hasText("Articles") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The title ("Arkitekturo", at the top of the home screen) on the screen, even partly. */
    private fun titleShown() = rule.onAllNodes(hasText("Arkitekturo")).fetchSemanticsNodes()
        .any { it.boundsInRoot.bottom > 0f && it.boundsInRoot.height > 0f }

    /** Where an entry of the list is on the screen. */
    private fun topOf(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top

    @Test fun typingAfterALetterKeepsTheResultsUnderTheField() {
        rule.onAllNodes(hasText("Articles") and hasClickAction()).onFirst().performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasText("E") and hasClickAction()).onFirst().performClick()
        rule.waitForIdle()
        assertFalse("after the letter, the title is scrolled away", titleShown())

        // The field tapped, and a moment to think before typing: the keyboard opens, and the list must stay where the
        // letter put it (it used to slide back up, slowly, to the title: the bug's fourth return, 2026-12-17).
        val before = topOf("Ébrasement")
        rule.onAllNodes(hasSetTextAction()).onFirst().performClick()
        Thread.sleep(4_000)
        rule.waitForIdle()
        val after = topOf("Ébrasement")
        assertTrue("the field tapped, the list moved: « Ébrasement » from $before to ${after ?: "off the screen"}",
            before != null && after != null && kotlin.math.abs(after - before) <= 4f)
        for (letter in listOf("v", "o", "u")) {
            rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput(letter)
            // every frame until the results are in (the search waits 150 ms, then runs off the main thread)
            rule.mainClock.autoAdvance = false
            repeat(120) { frame ->
                rule.runOnUiThread { rule.mainClock.advanceTimeByFrame() }
                assertFalse("typing « $letter », frame $frame: the list went back up to the title", titleShown())
                Thread.sleep(8)
            }
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            assertFalse("typing « $letter », results in: the list went back up to the title", titleShown())
        }
        assertTrue("the results of « vou » are shown", rule.onAllNodes(hasText("Voûte")).fetchSemanticsNodes().isNotEmpty())
    }
}
