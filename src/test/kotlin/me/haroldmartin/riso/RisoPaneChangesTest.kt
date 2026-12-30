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
            primaryPane = { Text("Main") },
            secondaryPane = { PageOrForm(tag = "secondary") },
            activePane = RisoPane.Secondary,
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

    @Test
    fun autoModePaneGainsATextFieldAsWidthReachesBreakpoint() {
        var width by mutableStateOf(600.dp)
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(width = width, height = 500.dp),
                    layoutMode = RisoLayoutMode.Auto,
                    primaryPane = { PageOrForm(tag = "primary") },
                    secondaryPane = { Text("Side") },
                )
            }
        }
        composeRule.onNodeWithText("Side").assertDoesNotExist()

        composeRule.runOnIdle {
            isForm = true
            width = 900.dp
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("primary").assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
    }

    @Test
    fun autoModeFocusedFieldKeepsItsFocusAndTextAcrossBreakpoint() {
        var width by mutableStateOf(600.dp)
        isForm = true
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    modifier = Modifier.size(width = width, height = 500.dp),
                    layoutMode = RisoLayoutMode.Auto,
                    primaryPane = { PageOrForm(tag = "primary") },
                    secondaryPane = { Text("Side") },
                )
            }
        }
        val field = composeRule.onNodeWithTag("primary")
        field.requestFocus()
        field.performTextInput("Milk")

        composeRule.runOnIdle { width = 900.dp }
        composeRule.onNodeWithText("Side").assertIsDisplayed()
        field.assertIsFocused().performTextInput(" and eggs")
        field.assertTextContains("Milk and eggs")

        composeRule.runOnIdle { width = 600.dp }
        composeRule.onNodeWithText("Side").assertDoesNotExist()
        field.assertIsFocused().assertTextContains("Milk and eggs")
    }

    @Test
    fun appearingSecondaryPaneKeepsPrimaryFieldFocusedAndDoesNotCrash() {
        var hasSecondary by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoAdaptivePaneLayout(
                    layoutMode = RisoLayoutMode.TwoPane,
                    primaryPane = { PageOrForm(tag = "primary") },
                    secondaryPane = if (hasSecondary) {
                        { Text("Side") }
                    } else {
                        null
                    },
                )
            }
        }

        composeRule.runOnIdle {
            isForm = true
            hasSecondary = true
        }
        composeRule.waitForIdle()

        val field = composeRule.onNodeWithTag("primary")
        field.assertIsDisplayed()
        composeRule.onNodeWithText("Side").assertIsDisplayed()
        field.requestFocus()
        field.performTextInput("Tea")

        composeRule.runOnIdle { hasSecondary = false }
        composeRule.onNodeWithText("Side").assertDoesNotExist()
        field.assertIsFocused().performTextInput(" and toast")
        field.assertTextContains("Tea and toast")

        composeRule.runOnIdle { hasSecondary = true }
        composeRule.onNodeWithText("Side").assertIsDisplayed()
        field.assertIsFocused().assertTextContains("Tea and toast")
    }

    // Rotating the device must not interrupt typing.
    @Test
    fun focusedFieldKeepsItsFocusAndTextWhenTheArrangementChanges() =
        checkFocusedFieldKeepsFocus(pane = RisoPane.Primary)

    // Shifting the secondary pane after an appearing primary pane must keep its focus too.
    @Test
    fun secondaryFocusedFieldKeepsItsFocusAndTextWhenTheArrangementChanges() =
        checkFocusedFieldKeepsFocus(pane = RisoPane.Secondary)

    private fun checkFocusedFieldKeepsFocus(pane: RisoPane) {
        isForm = true
        showPanes(
            primaryPane = { if (pane == RisoPane.Primary) PageOrForm(tag = "field") else Text("Side") },
            secondaryPane = { if (pane == RisoPane.Secondary) PageOrForm(tag = "field") else Text("Side") },
            activePane = pane,
        )
        val field = composeRule.onNodeWithTag("field")
        field.requestFocus()
        field.performTextInput("Milk")

        changeTo(isForm = true, layoutMode = RisoLayoutMode.TwoPane)
        composeRule.onNodeWithText("Side").assertIsDisplayed()
        field.assertIsFocused().performTextInput(" and eggs")
        field.assertTextContains("Milk and eggs")

        changeTo(isForm = true, layoutMode = RisoLayoutMode.SinglePane)
        composeRule.onNodeWithText("Side").assertDoesNotExist()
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

    @Test
    fun shortPaneContentStaysAtTopStartInLtr() = checkShortContentBounds(
        direction = LayoutDirection.Ltr,
        centered = DpRect(left = 151.dp, top = 0.dp, right = 231.dp, bottom = 40.dp),
        primary = DpRect(left = 0.dp, top = 0.dp, right = 80.dp, bottom = 40.dp),
        secondary = DpRect(left = 261.dp, top = 0.dp, right = 341.dp, bottom = 40.dp),
    )

    @Test
    fun shortPaneContentStaysAtTopStartInRtl() = checkShortContentBounds(
        direction = LayoutDirection.Rtl,
        centered = DpRect(left = 271.dp, top = 0.dp, right = 351.dp, bottom = 40.dp),
        primary = DpRect(left = 421.dp, top = 0.dp, right = 501.dp, bottom = 40.dp),
        secondary = DpRect(left = 160.dp, top = 0.dp, right = 240.dp, bottom = 40.dp),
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

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.SinglePane }
        assertEquals(centered, paneBounds("secondary"))
        composeRule.onNodeWithTag("primary").assertDoesNotExist()

        composeRule.runOnIdle { activePane = RisoPane.Primary }
        assertEquals(centered, paneBounds("primary"))
        composeRule.onNodeWithTag("secondary").assertDoesNotExist()
    }

    private fun checkShortContentBounds(
        direction: LayoutDirection,
        centered: DpRect,
        primary: DpRect,
        secondary: DpRect,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme(layout = RisoLayoutTokens(singlePaneMaxWidth = 200.dp, paneGap = 21.dp)) {
                    RisoAdaptivePaneLayout(
                        modifier = Modifier.size(width = 501.dp, height = 300.dp).testTag("layout"),
                        layoutMode = layoutMode,
                        primaryPane = { Box(modifier = Modifier.size(width = 80.dp, height = 40.dp).testTag("primary")) },
                        secondaryPane = { Box(modifier = Modifier.size(width = 80.dp, height = 40.dp).testTag("secondary")) },
                    )
                }
            }
        }
        assertEquals(centered, paneBounds("primary"))

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.TwoPane }
        assertEquals(primary, paneBounds("primary"))
        assertEquals(secondary, paneBounds("secondary"))

        composeRule.runOnIdle { layoutMode = RisoLayoutMode.SinglePane }
        assertEquals(centered, paneBounds("primary"))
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
        secondaryPane: @Composable () -> Unit,
        activePane: RisoPane = RisoPane.Primary,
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
