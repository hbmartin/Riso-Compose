package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// A pane's content and the arrangement of the panes often change in the same update, for example when a page turns
// into a form beside a preview.
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
class RisoPaneChangesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var isForm by mutableStateOf(false)
    private var layoutMode by mutableStateOf(RisoLayoutMode.SinglePane)

    @Test
    fun primaryPaneGainsATextFieldAsItBecomesTwoPane() {
        showPanes(primaryPane = { PageOrForm(tag = "primary") }, secondaryPane = { Text("Side") })

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
    }

    @Test
    fun secondaryPaneGainsATextFieldAsItBecomesTwoPane() {
        showPanes(
            activePane = RisoPane.Secondary,
            primaryPane = { Text("Main") },
            secondaryPane = { PageOrForm(tag = "secondary") },
        )

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithText("Main").assertIsDisplayed()
        composeRule.onNodeWithTag("secondary").assertIsDisplayed()
    }

    @Test
    fun bothPanesGainATextFieldAsTheyBecomeTwoPane() {
        showPanes(primaryPane = { PageOrForm(tag = "primary") }, secondaryPane = { PageOrForm(tag = "secondary") })

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithTag("secondary").assertIsDisplayed()
    }

    @Test
    fun paneGainsATextFieldAsItBecomesSinglePane() {
        layoutMode = RisoLayoutMode.TwoPane
        showPanes(primaryPane = { PageOrForm(tag = "primary") }, secondaryPane = { Text("Side") })

        changeTo(isForm = true, layoutMode = RisoLayoutMode.SinglePane)

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertDoesNotExist()
    }

    // Callers can use movable content of their own.
    @Test
    fun paneGainsMovableContentAsItBecomesTwoPane() {
        showPanes(
            primaryPane = {
                if (isForm) {
                    Box { remember { movableContentOf { Text("Moves") } }() }
                } else {
                    Text("Page")
                }
            },
            secondaryPane = { Text("Side") },
        )

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithText("Moves").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
    }

    @Test
    fun pickerPaneGainsATextFieldAsItBecomesTwoPane() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = "Picker",
                    layoutMode = layoutMode,
                    primaryPane = { PageOrForm(tag = "primary") },
                    secondaryPane = { Text("Side") },
                )
            }
        }

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
    }

    @Test
    fun scaffoldPaneGainsATextFieldAsItBecomesTwoPane() = checkScaffoldPaneGainsATextField(scrollPanes = true)

    // The scaffold composes the content of a pane it scrolls separately, but a pane that scrolls itself is composed
    // together with the layout.
    @Test
    fun selfScrollingScaffoldPaneGainsATextFieldAsItBecomesTwoPane() =
        checkScaffoldPaneGainsATextField(scrollPanes = false)

    private fun checkScaffoldPaneGainsATextField(scrollPanes: Boolean) {
        composeRule.setContent {
            RisoTheme {
                RisoScaffold(
                    layoutMode = layoutMode,
                    scrollPanes = scrollPanes,
                    primaryPane = { PageOrForm(tag = "primary") },
                    secondaryPane = { Text("Side") },
                )
            }
        }

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
    }

    // Rotating the device must not interrupt typing.
    @Test
    fun focusedFieldKeepsItsFocusAndTextWhenTheArrangementChanges() {
        isForm = true
        showPanes(primaryPane = { PageOrForm(tag = "primary") }, secondaryPane = { Text("Side") })
        val field = composeRule.onNodeWithTag("primary")
        field.requestFocus()
        field.performTextInput("Milk")

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)
        field.assertIsFocused().performTextInput(" and eggs")
        field.assertTextContains("Milk and eggs")

        changeTo(isForm = true, layoutMode = RisoLayoutMode.SinglePane)
        field.assertIsFocused().assertTextContains("Milk and eggs")
    }

    @Test
    fun panesShareTheWidthOrCenterTheActiveOne() = checkPaneBounds(
        direction = LayoutDirection.Ltr,
        primary = DpRect(left = 0.dp, top = 0.dp, right = 240.dp, bottom = 300.dp),
        secondary = DpRect(left = 261.dp, top = 0.dp, right = 501.dp, bottom = 300.dp),
    )

    @Test
    fun panesStartFromTheRightInRightToLeft() = checkPaneBounds(
        direction = LayoutDirection.Rtl,
        primary = DpRect(left = 261.dp, top = 0.dp, right = 501.dp, bottom = 300.dp),
        secondary = DpRect(left = 0.dp, top = 0.dp, right = 240.dp, bottom = 300.dp),
    )

    // The odd width leaves a single pane half a pixel off center, so this also pins how that rounds.
    private fun checkPaneBounds(direction: LayoutDirection, primary: DpRect, secondary: DpRect) {
        var activePane by mutableStateOf(RisoPane.Primary)
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 200.dp, paneGap = 21.dp)) {
                    RisoAdaptivePaneLayout(
                        modifier = Modifier.size(width = 501.dp, height = 300.dp).testTag("layout"),
                        layoutMode = layoutMode,
                        activePane = activePane,
                        primaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("primary")) },
                        secondaryPane = { Box(modifier = Modifier.fillMaxSize().testTag("secondary")) },
                    )
                }
            }
        }
        val centered = DpRect(left = 151.dp, top = 0.dp, right = 351.dp, bottom = 300.dp)
        assertEquals(centered, paneBounds("primary"))
        composeRule.onNodeWithTag("secondary").assertDoesNotExist()

        composeRule.runOnIdle { activePane = RisoPane.Secondary }
        assertEquals(centered, paneBounds("secondary"))
        composeRule.onNodeWithTag("primary").assertDoesNotExist()

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.TwoPane }
        assertEquals(primary, paneBounds("primary"))
        assertEquals(secondary, paneBounds("secondary"))
    }

    // Relative to the layout, which the test's root can place anywhere.
    private fun paneBounds(tag: String): DpRect {
        val layout = composeRule.onNodeWithTag("layout").getBoundsInRoot()
        val pane = composeRule.onNodeWithTag(tag).getBoundsInRoot()
        return DpRect(
            left = pane.left - layout.left,
            top = pane.top - layout.top,
            right = pane.right - layout.left,
            bottom = pane.bottom - layout.top,
        )
    }

    private fun showPanes(
        primaryPane: @Composable () -> Unit,
        activePane: RisoPane = RisoPane.Primary,
        secondaryPane: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    layoutMode = layoutMode,
                    activePane = activePane,
                    primaryPane = primaryPane,
                    secondaryPane = secondaryPane,
                )
            }
        }
    }

    private fun changeTo(isForm: Boolean, layoutMode: RisoLayoutMode) {
        composeRule.runOnIdle {
            this.isForm = isForm
            this.layoutMode = layoutMode
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun PageOrForm(tag: String) {
        if (isForm) {
            RisoTextField(state = rememberTextFieldState(), label = "Name", modifier = Modifier.testTag(tag))
        } else {
            Text("Page")
        }
    }
}
