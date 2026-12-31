package me.haroldmartin.riso

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

private val PLACES = listOf("Notes", "Calendar", "Settings")

@RunWith(AndroidJUnit4::class)
class RisoTabBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var place by mutableStateOf("Notes")

    private fun showBar(isLastEnabled: Boolean = true) = composeRule.setContent {
        RisoTheme {
            RisoTabBar {
                PLACES.forEach { name ->
                    RisoTab(
                        selected = name == place,
                        onClick = { place = name },
                        icon = { RisoGlyph(glyph = RisoGlyphKind.Edit) },
                        modifier = Modifier.testTag(name),
                        enabled = isLastEnabled || name != PLACES.last(),
                    ) { Text(name) }
                }
            }
        }
    }

    @Test
    fun aClickSelectsATabAndEachAnnouncesWhetherItIsSelected() {
        showBar()
        composeRule.onNodeWithText("Notes")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()

        composeRule.onNodeWithText("Calendar").assertIsNotSelected().performClick().assertIsSelected()

        composeRule.onNodeWithText("Notes").assertIsNotSelected()
    }

    // The bold label is wider than the plain one, which only native graphics measures.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun selectingATabMovesNothing() {
        showBar()
        fun bounds() = PLACES.map { name -> composeRule.onNodeWithTag(name).getBoundsInRoot() }
        val before = bounds()

        composeRule.onNodeWithTag("Settings").performClick().assertIsSelected()

        assertEquals(before, bounds())
        assertEquals("tabs of different widths", 1, before.map { (it.right - it.left).value.toInt() }.distinct().size)
        assertTrue("a tab is lower than a touch target", before.all { (it.bottom - it.top).value >= 48f })
    }

    // The label is composed in both weights, and accessibility services must hear it once.
    @Test
    fun theWeightThatIsNotShownIsNotAnnounced() {
        showBar()
        fun announced(name: String) = composeRule.onNodeWithTag(name).fetchSemanticsNode().config[SemanticsProperties.Text]

        PLACES.forEach { name -> assertEquals(listOf(AnnotatedString(name)), announced(name)) }
    }

    @Test
    fun aDisabledTabCannotBeSelected() {
        showBar(isLastEnabled = false)

        composeRule.onNodeWithText("Settings").assertIsNotEnabled().performClick()

        assertEquals("Notes", place)
    }
}
