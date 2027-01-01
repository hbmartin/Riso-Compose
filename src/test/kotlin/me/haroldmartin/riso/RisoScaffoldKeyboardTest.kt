package me.haroldmartin.riso

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// What a scaffold does with the soft keyboard of an edge-to-edge window. Robolectric has no keyboard, so the tests
// send the insets one would bring to the Compose view by hand.
@RunWith(AndroidJUnit4::class)
class RisoScaffoldKeyboardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val content get() = composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    private val screenPadding get() = with(composeRule.density) { RisoThemeDefaults.layout.screenPadding.roundToPx() }

    @Test
    fun aPaneEndsAtTheKeyboard() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        repeat(30) { Text("Line $it") }
                        RisoButton(onClick = {}) { Text("Save") }
                    },
                )
            }
        }
        val keyboardTop = showKeyboard(height = content.height * 3 / 5)

        composeRule.onNodeWithText("Save").performScrollTo().assertIsDisplayed()
        val save = bottomOf("Save")
        assertTrue("Save ends at $save, the keyboard starts at $keyboardTop", save <= keyboardTop)
    }

    // The keyboard's inset is measured from the bottom of the window, so it has the navigation bar's in it.
    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun theBarsAndTheActionStayAboveTheKeyboardAndItsInsetCountsTheNavigationBarOnce() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = { repeat(30) { Text("Line $it") } },
                    topBar = { RisoTopBar(title = "Notes") },
                    floatingActionButton = { RisoFloatingActionButton(onClick = {}) { Text("Add") } },
                    bottomBar = { Box(modifier = Modifier.fillMaxWidth().height(20.dp).testTag("bottom")) },
                )
            }
        }
        val withoutKeyboard = showKeyboard(height = 0, navigationBar = 48)
        assertEquals(withoutKeyboard - 48 - screenPadding, bottomOfTag("bottom"))

        val keyboardTop = showKeyboard(height = 300, navigationBar = 48)

        assertEquals(keyboardTop - screenPadding, bottomOfTag("bottom"))
        composeRule.onNodeWithText("Notes").assertIsDisplayed()
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        assertTrue(bottomOf("Add") < bottomOfTag("bottom"))
    }

    // What is left above the keyboard is lower than two panes side by side need, and still they stay: a pane that
    // left would take the field that has the focus with it, and the keyboard would close again.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun theKeyboardDoesNotChangeTheArrangement() {
        var arrangement: RisoPaneArrangement? = null
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        arrangement = LocalRisoPaneArrangement.current
                        Text("List")
                    },
                    secondaryPane = {
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                    },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.performClick().assertIsFocused()
        composeRule.runOnIdle { assertEquals(RisoPaneArrangement.SideBySide, arrangement) }

        val keyboardTop = showKeyboard(height = content.height * 3 / 5)

        composeRule.runOnIdle { assertEquals(RisoPaneArrangement.SideBySide, arrangement) }
        composeRule.onNodeWithText("List").assertIsDisplayed()
        field.assertIsFocused().assertIsDisplayed()
        assertTrue(bottomOfTag("field") <= keyboardTop)
    }

    // The way to get a scaffold above the keyboard before it did that itself.
    @Test
    fun aKeyboardInsetAParentTookIsNotTakenAgain() {
        var modifier by mutableStateOf<Modifier>(Modifier)
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    modifier = modifier,
                    scrollPanes = false,
                    primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("pane")) },
                )
            }
        }
        val keyboardTop = showKeyboard(height = content.height * 3 / 5)
        assertEquals(keyboardTop - screenPadding, bottomOfTag("pane"))

        composeRule.runOnIdle { modifier = Modifier.imePadding() }

        assertEquals(keyboardTop - screenPadding, bottomOfTag("pane"))
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp")
    fun theFieldWithTheFocusStaysAboveTheKeyboardThatOpensOverIt() {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    primaryPane = {
                        Spacer(modifier = Modifier.height(480.dp))
                        RisoTextField(
                            state = rememberTextFieldState(),
                            label = "Note",
                            modifier = Modifier.testTag("field"),
                        )
                        Spacer(modifier = Modifier.height(600.dp))
                    },
                )
            }
        }
        val field = composeRule.onNodeWithTag("field")
        field.assertIsDisplayed().performClick().assertIsFocused()
        val keyboard = content.height * 3 / 5
        assertTrue("the keyboard opens over the field", bottomOfTag("field") > content.height - keyboard)

        val keyboardTop = showKeyboard(height = keyboard)

        field.assertIsFocused().assertIsDisplayed()
        assertTrue(bottomOfTag("field") <= keyboardTop)
    }

    private fun bottomOf(text: String): Int =
        composeRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.bottom.toInt()

    private fun bottomOfTag(tag: String): Int =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.bottom.toInt()

    // Returns where the keyboard's top edge is, or the window's bottom edge without a keyboard.
    private fun showKeyboard(height: Int, navigationBar: Int = 0): Int {
        val view = content
        composeRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeRule.waitForIdle()
        return view.height - height
    }
}
